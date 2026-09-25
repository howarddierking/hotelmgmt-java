package com.hotel.app.observability;

import com.hotel.core.shared.ModelSlice;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import org.axonframework.messaging.commandhandling.GenericCommandMessage;
import org.axonframework.messaging.core.Message;
import org.axonframework.messaging.core.MessageType;
import org.axonframework.messaging.eventhandling.GenericEventMessage;
import org.axonframework.messaging.tracing.SpanScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * INV-10: each execution of a slice is one trace, rooted in a span carrying the slice's model name,
 * and work another slice's event causes is linked, not nested.
 */
class OpenTelemetrySpanFactoryTest {

    private record Book() {
    }

    private record Booked() {
    }

    private static final ModelSlice BOOK_ROOM = ModelSlice.handling("book_room", "Book Room", Book.class);
    private static final ModelSlice VIEW = ModelSlice
            .handling("view_room_availability", "View Room Availability")
            .runningProcessor("Projection_RoomAvailability");

    private final InMemorySpanExporter exporter = InMemorySpanExporter.create();
    private SdkTracerProvider tracerProvider;
    private OpenTelemetrySdk openTelemetry;
    private OpenTelemetrySpanFactory factory;

    @BeforeEach
    void setUp() {
        tracerProvider = SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(exporter)).build();
        openTelemetry = OpenTelemetrySdk.builder()
                .setTracerProvider(tracerProvider)
                .setPropagators(ContextPropagators.create(W3CTraceContextPropagator.getInstance()))
                .build();
        factory = OpenTelemetrySpanFactory.using(openTelemetry, List.of(BOOK_ROOM, VIEW));
    }

    @AfterEach
    void tearDown() {
        tracerProvider.close();
    }

    @Test
    @SuppressWarnings("try") // the Scope is closed for its side effect, not read
    void theRequestThatDispatchesASlicesCommandBecomesTheSlicesSpan() {
        var server = openTelemetry.getTracer("test").spanBuilder("POST *").setSpanKind(SpanKind.SERVER).startSpan();
        try (Scope ignored = server.makeCurrent()) {
            SpanScope bus = factory.createDispatchSpan("CommandBus.dispatch", command(), null).start();
            // Axon dispatches again beneath its own span; that must not rename the bus span.
            bus.within(() -> {
                factory.createDispatchSpan("CommandBusConnector.dispatch", command(), null).start().close();
                return null;
            });
            bus.close();
        }
        server.end();

        SpanData root = span("Book Room");
        assertThat(root.getKind()).isEqualTo(SpanKind.SERVER);
        assertThat(root.getAttributes().get(SliceCatalog.SLICE_ID)).isEqualTo("book_room");
        assertThat(root.getAttributes().get(SliceCatalog.SLICE_NAME)).isEqualTo("Book Room");
        assertThat(span("CommandBus.dispatch").getParentSpanId()).isEqualTo(root.getSpanId());
        assertThat(span("CommandBusConnector.dispatch").getTraceId()).isEqualTo(root.getTraceId());
    }

    @Test
    void withNothingActiveTheDispatchIsTheSlicesSpan() {
        factory.createDispatchSpan("CommandBus.dispatch", command(), null).start().close();

        SpanData root = span("Book Room");
        assertThat(root.getParentSpanContext().isValid()).isFalse();
        assertThat(root.getAttributes().get(SliceCatalog.SLICE_ID)).isEqualTo("book_room");
    }

    @Test
    void aProcessorBatchIsNamedForTheSliceThatOwnsTheProcessor() {
        factory.createRootSpan("StreamingEventProcessor.batch", null)
               .addAttribute("axoniq.event_processor.name", "Projection_RoomAvailability")
               .start()
               .close();

        SpanData root = span("View Room Availability");
        assertThat(root.getAttributes().get(SliceCatalog.SLICE_ID)).isEqualTo("view_room_availability");
    }

    @Test
    void anEventFromAnotherSliceIsLinkedNotNested() {
        SpanScope publisher = factory.createDispatchSpan("EventSink.publish", event(), null).start();
        Message published = publisher.span().propagateContext(event());
        publisher.close();

        SpanScope batch = factory.createRootSpan("StreamingEventProcessor.batch", null)
                                 .addAttribute("axoniq.event_processor.name", "Projection_RoomAvailability")
                                 .start();
        batch.within(() -> {
            factory.createContextParentHandlerSpan("EventProcessor.process", published, null).start().close();
            return null;
        });
        batch.close();

        SpanData publish = span("EventSink.publish");
        SpanData handled = span("EventProcessor.process");
        assertThat(handled.getTraceId()).isEqualTo(span("View Room Availability").getTraceId())
                                        .isNotEqualTo(publish.getTraceId());
        assertThat(handled.getLinks()).anySatisfy(link ->
                assertThat(link.getSpanContext().getSpanId()).isEqualTo(publish.getSpanId()));
    }

    private static Message command() {
        return new GenericCommandMessage(new MessageType("test.Book"), new Book());
    }

    private static Message event() {
        return new GenericEventMessage(new MessageType("test.Booked"), new Booked());
    }

    private SpanData span(String name) {
        return exporter.getFinishedSpanItems().stream()
                       .filter(span -> span.getName().equals(name))
                       .findFirst()
                       .orElseThrow(() -> new AssertionError("no span named " + name + " in "
                               + exporter.getFinishedSpanItems().stream().map(SpanData::getName).toList()));
    }

}
