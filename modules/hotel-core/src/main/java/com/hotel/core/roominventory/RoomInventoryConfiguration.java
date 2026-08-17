package com.hotel.core.roominventory;

import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/**
 * Wires the read slice: one streaming processor feeding the projection, plus the query
 * handlers that serve it.
 *
 * <p>The {@link RoomViewRepository} is resolved from the component registry rather than
 * constructed here — the composition root decides whether that is the Postgres adapter or
 * an in-memory one.
 */
public final class RoomInventoryConfiguration {

    /**
     * Processor name. It is the key under which the tracking token is stored, so renaming it
     * makes the processor restart from the beginning of the stream. Treat it as permanent.
     */
    public static final String PROCESSOR_NAME = "Projection_Rooms";

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "RoomInventoryProjection",
                        cfg -> new RoomInventoryProjection(cfg.getComponent(RoomViewRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("RoomQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new RoomQueryHandler(cfg.getComponent(RoomViewRepository.class))
                )
                .build();

        return configurer
                .registerQueryHandlingModule(queryHandling)
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(
                                ps -> ps.processor(projectionProcessor)
                        )
                ));
    }

    private RoomInventoryConfiguration() {
    }
}
