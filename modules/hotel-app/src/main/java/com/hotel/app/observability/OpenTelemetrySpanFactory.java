package com.hotel.app.observability;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.SpanBuilder;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.context.propagation.TextMapSetter;
import org.axonframework.common.infra.ComponentDescriptor;
import org.axonframework.messaging.core.Message;
import org.axonframework.messaging.core.unitofwork.ProcessingContext;
import org.axonframework.messaging.tracing.Span;
import org.axonframework.messaging.tracing.SpanFactory;
import org.axonframework.messaging.tracing.SpanScope;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Bridges Axon Framework's tracing SPI onto OpenTelemetry.
 *
 * <p>Axon 5 ships the tracing decorators but only a logging {@code SpanFactory}; the
 * OpenTelemetry bridge AxonIQ publishes is a commercially licensed module. This class is the
 * Apache-2.0 alternative, written against the OpenTelemetry API directly. Registering it as a
 * {@code SpanFactory} component is all that is needed — Axon then decorates the command bus,
 * query bus, event bus, event store and every event processor automatically.
 *
 * <p><strong>Why traces survive the hops.</strong> An event-sourced system crosses process and
 * thread boundaries constantly. Two mechanisms keep one trace intact across them:
 * <ul>
 *   <li><em>Message metadata</em> carries the W3C {@code traceparent}, so a command dispatched
 *       to another node resumes the caller's trace on arrival.</li>
 *   <li><em>{@link ProcessingContext}</em> carries the active {@link SpanScope}, so a child
 *       span nests under the right parent even when the work has moved to a different thread.
 *       Relying on OpenTelemetry's thread-local {@code Context.current()} alone would silently
 *       reparent — or orphan — spans in Axon's async pipeline.</li>
 * </ul>
 */
public final class OpenTelemetrySpanFactory implements SpanFactory {

    private static final String INSTRUMENTATION_SCOPE = "com.hotel.axon";

    private static final String ATTR_MESSAGE_ID = "axon.message.id";
    private static final String ATTR_MESSAGE_TYPE = "axon.message.type";
    private static final String ATTR_PAYLOAD_TYPE = "axon.message.payload_type";

    private final Tracer tracer;
    private final TextMapPropagator propagator;

    OpenTelemetrySpanFactory(Tracer tracer, TextMapPropagator propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    /**
     * Uses whatever {@link OpenTelemetry} instance is globally installed — in practice the one
     * the OpenTelemetry java agent installs at startup. That shared instance is what makes
     * Axon's spans join the same traces as the agent's HTTP, JDBC and Kafka spans.
     */
    public static OpenTelemetrySpanFactory usingGlobalOpenTelemetry() {
        OpenTelemetry openTelemetry = GlobalOpenTelemetry.get();
        return new OpenTelemetrySpanFactory(
                openTelemetry.getTracer(INSTRUMENTATION_SCOPE),
                openTelemetry.getPropagators().getTextMapPropagator()
        );
    }

    /** Dispatching a message: the current work causes a message to be sent. */
    @Override
    public Span createDispatchSpan(String operationName, Message message, @Nullable ProcessingContext context) {
        Context parent = parentOf(context);
        return new OtelSpan(
                messageAttributes(builder(operationName, SpanKind.PRODUCER).setParent(parent), message),
                parent,
                propagator
        );
    }

    /** Handling a message that arrived from elsewhere: the parent lives in the message metadata. */
    @Override
    public Span createHandlerSpan(String operationName, Message message, @Nullable ProcessingContext context) {
        Context parent = extract(message);
        return new OtelSpan(
                messageAttributes(builder(operationName, SpanKind.CONSUMER).setParent(parent), message),
                parent,
                propagator
        );
    }

    /**
     * Handling a message that should nest under the <em>local</em> work in progress rather than
     * under whatever trace the message itself carries.
     */
    @Override
    public Span createContextParentHandlerSpan(String operationName, Message message,
                                               @Nullable ProcessingContext context) {
        Context parent = parentOf(context);
        return new OtelSpan(
                messageAttributes(builder(operationName, SpanKind.CONSUMER).setParent(parent), message),
                parent,
                propagator
        );
    }

    /**
     * Handling a message whose cause is a second, related message — the parent comes from the
     * handled message, and the related one is attached as a link.
     */
    @Override
    public Span createLinkedHandlerSpan(String operationName, Message message, Message linkedMessage,
                                        @Nullable ProcessingContext context) {
        Context parent = extract(message);
        SpanBuilder builder = builder(operationName, SpanKind.CONSUMER).setParent(parent);
        addLink(builder, linkedMessage);
        return new OtelSpan(messageAttributes(builder, message), parent, propagator);
    }

    /**
     * Deliberately starts a new trace, linked to the message that triggered it. Used where
     * joining the originating trace would produce an unboundedly long one — a projection
     * replaying a year of history should not hang off the HTTP request that started the replay.
     */
    @Override
    public Span createDisconnectedHandlerSpan(String operationName, Message message,
                                              @Nullable ProcessingContext context) {
        SpanBuilder builder = builder(operationName, SpanKind.CONSUMER).setNoParent();
        addLink(builder, message);
        return new OtelSpan(messageAttributes(builder, message), Context.root(), propagator);
    }

    /** Internal work inside the framework, nested under the current unit of work. */
    @Override
    public Span createInternalSpan(String operationName, @Nullable ProcessingContext context) {
        Context parent = parentOf(context);
        return new OtelSpan(builder(operationName, SpanKind.INTERNAL).setParent(parent), parent, propagator);
    }

    @Override
    public Span createRootSpan(String operationName, @Nullable ProcessingContext context) {
        return new OtelSpan(builder(operationName, SpanKind.INTERNAL).setNoParent(), Context.root(), propagator);
    }

    @Override
    public void describeTo(ComponentDescriptor descriptor) {
        descriptor.describeProperty("instrumentationScope", INSTRUMENTATION_SCOPE);
    }

    private SpanBuilder builder(String operationName, SpanKind kind) {
        return tracer.spanBuilder(operationName).setSpanKind(kind);
    }

    /**
     * Resolves the parent OpenTelemetry context, preferring the span Axon recorded on the
     * {@link ProcessingContext} over the thread-local one. See the class javadoc.
     */
    private static Context parentOf(@Nullable ProcessingContext processingContext) {
        if (processingContext != null) {
            SpanScope scope = SpanScope.fromContext(processingContext);
            if (scope instanceof OtelSpanScope otelScope) {
                return otelScope.otelContext();
            }
        }
        return Context.current();
    }

    private Context extract(Message message) {
        return propagator.extract(Context.root(), message.metadata(), MetadataGetter.INSTANCE);
    }

    private void addLink(SpanBuilder builder, Message message) {
        io.opentelemetry.api.trace.Span linked = io.opentelemetry.api.trace.Span.fromContext(extract(message));
        if (linked.getSpanContext().isValid()) {
            builder.addLink(linked.getSpanContext());
        }
    }

    private static SpanBuilder messageAttributes(SpanBuilder builder, Message message) {
        return builder
                .setAttribute(ATTR_MESSAGE_ID, message.identifier())
                .setAttribute(ATTR_MESSAGE_TYPE, message.type().toString())
                .setAttribute(ATTR_PAYLOAD_TYPE, message.payloadType().getName());
    }

    private static final class OtelSpan implements Span {

        private final SpanBuilder builder;
        /**
         * The context this span will hang off. Kept explicitly rather than reading
         * {@code Context.current()} at start time: {@code start()} may well run on a different
         * thread than the one that created the span, where the thread-local context belongs to
         * unrelated work.
         */
        private final Context parent;
        private final TextMapPropagator propagator;
        private final Map<String, String> pendingAttributes = new HashMap<>();
        private final List<Throwable> pendingExceptions = new ArrayList<>();

        private volatile io.opentelemetry.api.trace.@Nullable Span span;
        private volatile @Nullable Context context;

        private OtelSpan(SpanBuilder builder, Context parent, TextMapPropagator propagator) {
            this.builder = builder;
            this.parent = parent;
            this.propagator = propagator;
        }

        @Override
        public SpanScope start() {
            pendingAttributes.forEach(builder::setAttribute);
            pendingAttributes.clear();
            io.opentelemetry.api.trace.Span started = builder.startSpan();
            Context startedContext = parent.with(started);
            this.span = started;
            this.context = startedContext;
            pendingExceptions.forEach(t -> record(started, t));
            pendingExceptions.clear();
            return new OtelSpanScope(this, started, startedContext);
        }

        @Override
        public Span addAttribute(String key, String value) {
            io.opentelemetry.api.trace.Span current = span;
            if (current != null) {
                current.setAttribute(key, value);
            } else {
                pendingAttributes.put(key, value);
            }
            return this;
        }

        @Override
        public Span recordException(Throwable t) {
            io.opentelemetry.api.trace.Span current = span;
            if (current != null) {
                record(current, t);
            } else {
                // A failure before the span started would otherwise be dropped silently, which
                // is worse than a missing span: the trace would show a successful operation.
                pendingExceptions.add(t);
            }
            return this;
        }

        private static void record(io.opentelemetry.api.trace.Span span, Throwable t) {
            span.recordException(t);
            span.setStatus(StatusCode.ERROR, t.getMessage() == null ? t.toString() : t.getMessage());
        }

        /**
         * Writes this span's identity into the message metadata as a W3C {@code traceparent},
         * so the receiving side — possibly another process — continues the same trace.
         */
        @Override
        @SuppressWarnings("unchecked")
        public <M extends Message> M propagateContext(M message) {
            Context toInject = context != null ? context : Context.current();
            Map<String, String> carrier = new HashMap<>();
            propagator.inject(toInject, carrier, MetadataSetter.INSTANCE);
            return carrier.isEmpty() ? message : (M) message.andMetadata(carrier);
        }
    }

    private static final class OtelSpanScope implements SpanScope {

        private final Span axonSpan;
        private final io.opentelemetry.api.trace.Span otelSpan;
        private final Context otelContext;
        private final AtomicBoolean closed = new AtomicBoolean(false);

        private OtelSpanScope(Span axonSpan, io.opentelemetry.api.trace.Span otelSpan, Context otelContext) {
            this.axonSpan = axonSpan;
            this.otelSpan = otelSpan;
            this.otelContext = otelContext;
        }

        Context otelContext() {
            return otelContext;
        }

        @Override
        public Span span() {
            return axonSpan;
        }

        @Override
        public boolean isClosed() {
            return closed.get();
        }

        @Override
        public void close() {
            // Axon closes scopes from several paths (doFinally, onComplete, explicit close);
            // ending an OpenTelemetry span twice would corrupt its duration.
            if (closed.compareAndSet(false, true)) {
                otelSpan.end();
            }
        }

        @Override
        @SuppressWarnings("try") // the Scope is closed for its side effect, not read
        public <T> T within(Supplier<T> operation) {
            try (Scope ignored = otelContext.makeCurrent()) {
                return operation.get();
            }
        }
    }

    private enum MetadataGetter implements TextMapGetter<Map<String, String>> {
        INSTANCE;

        @Override
        public Iterable<String> keys(Map<String, String> carrier) {
            return carrier.keySet();
        }

        @Override
        public @Nullable String get(@Nullable Map<String, String> carrier, String key) {
            return carrier == null ? null : carrier.get(key);
        }
    }

    private enum MetadataSetter implements TextMapSetter<Map<String, String>> {
        INSTANCE;

        @Override
        public void set(@Nullable Map<String, String> carrier, String key, String value) {
            if (carrier != null) {
                carrier.put(key, value);
            }
        }
    }
}
