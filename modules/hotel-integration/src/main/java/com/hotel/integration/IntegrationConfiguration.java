package com.hotel.integration;

import com.hotel.integration.outbound.IntegrationEventPublisher;
import com.hotel.integration.outbound.KafkaIntegrationEventPublisher;
import com.hotel.integration.outbound.RoomIntegrationEventTranslator;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registers the outbound integration pipeline.
 *
 * <p>The inbound consumer is not registered here: it is not driven by the event store, so
 * the composition root starts and stops it directly.
 */
public final class IntegrationConfiguration {

    /** Its own processor, therefore its own tracking token — see the class javadoc on the translator. */
    public static final String OUTBOUND_PROCESSOR_NAME = "Integration_Outbound_Rooms";

    public static EventSourcingConfigurer configure(
            EventSourcingConfigurer configurer,
            IntegrationSettings settings,
            JsonMapper jsonMapper
    ) {
        var publisher = new KafkaIntegrationEventPublisher(settings.bootstrapServers(), jsonMapper);

        var outboundProcessor = EventProcessorModule
                .pooledStreaming(OUTBOUND_PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "RoomIntegrationEventTranslator",
                        cfg -> new RoomIntegrationEventTranslator(cfg.getComponent(IntegrationEventPublisher.class))
                ))
                .notCustomized();

        return configurer
                .componentRegistry(registry -> registry
                        .registerComponent(IntegrationEventPublisher.class, cfg -> publisher))
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(
                                ps -> ps.processor(outboundProcessor)
                        )
                ));
    }

    private IntegrationConfiguration() {
    }
}
