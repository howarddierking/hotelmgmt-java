package com.hotel.integration;

import com.hotel.core.services.EmailGateway;
import com.hotel.core.services.PaymentGateway;
import com.hotel.integration.gateways.SimulatedEmailGateway;
import com.hotel.integration.gateways.SimulatedPaymentGateway;
import com.hotel.integration.outbound.IntegrationEventPublisher;
import com.hotel.integration.outbound.KafkaIntegrationEventPublisher;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the Kafka publisher and the stand-ins for the services the model calls: the Payment
 * Gateway and the Email Gateway. <strong>No slices publish yet.</strong>
 *
 * <p>The gateways are simulators (see {@link SimulatedPaymentGateway}), because there are no real
 * services to call. A real one is a different adapter for the same domain port; nothing in
 * {@code hotel-core} changes.
 *
 * <p>The machinery is here and working; nothing in the current event model has been chosen for
 * export. That restraint is deliberate: every event published becomes a contract other systems
 * depend on and is expensive to withdraw, so events go on a topic when something outside
 * genuinely needs them, not because they exist. Guest name and email are also personal data,
 * which is a decision to take on purpose rather than by default.
 *
 * <h2>Adding an outbound slice</h2>
 * <ol>
 *   <li>Add a versioned contract record in {@code contracts/}, distinct from the domain event
 *       even when the fields currently match.</li>
 *   <li>Add a translator with {@code @EventHandler} methods that map the domain event to it and
 *       publish through {@link IntegrationEventPublisher}.</li>
 *   <li>Register it here on its own {@code PooledStreamingEventProcessorModule}, so it gets its
 *       own tracking token and can lag or replay without affecting read models.</li>
 * </ol>
 *
 * <h2>Inbound</h2>
 * <p>{@link com.hotel.integration.inbound.PositionUpdatedConsumer} is the first. It is not driven by
 * the event store, so the composition root starts and stops it directly.
 *
 * <h2>Adding an inbound slice</h2>
 * <p>Consume the topic, translate to a <em>command</em> — never straight to an event — and let
 * the domain refuse it. Kafka delivers at-least-once, so make the command safe to replay: a
 * repeated command that trips its own DCB rule is already idempotent, and that is cheaper and
 * more reliable than a deduplication table.
 *
 * <p>Commit {@code b190217} has both directions fully worked through, if a concrete example is
 * easier to copy than this description.
 */
public final class IntegrationConfiguration {

    public static EventSourcingConfigurer configure(
            EventSourcingConfigurer configurer,
            IntegrationSettings settings,
            JsonMapper jsonMapper
    ) {
        var publisher = new KafkaIntegrationEventPublisher(settings.bootstrapServers(), jsonMapper);

        return configurer.componentRegistry(registry -> registry
                .registerComponent(IntegrationEventPublisher.class, cfg -> publisher)
                .registerComponent(PaymentGateway.class, cfg -> new SimulatedPaymentGateway())
                .registerComponent(EmailGateway.class, cfg -> new SimulatedEmailGateway()));
    }

    private IntegrationConfiguration() {
    }
}
