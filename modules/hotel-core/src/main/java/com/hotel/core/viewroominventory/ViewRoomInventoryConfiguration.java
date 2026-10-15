package com.hotel.core.viewroominventory;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/**
 * Wires the slice: one streaming processor feeding the projection, plus the query handler that
 * serves what it built. Same shape as {@code ViewRoomAvailabilityConfiguration}.
 */
public final class ViewRoomInventoryConfiguration {

    /**
     * Processor name, and therefore the key its tracking token is stored under.
     *
     * <p><strong>Permanent.</strong> Renaming it does not migrate the token; it starts a new
     * processor from the beginning of the stream.
     */
    public static final String PROCESSOR_NAME = "Projection_RoomInventory";

    public static final ModelSlice SLICE = ModelSlice
            .handling("view_room_inventory", "View Room Inventory", ListRoomInventory.class)
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "RoomInventoryProjection",
                        cfg -> new RoomInventoryProjection(cfg.getComponent(RoomInventoryRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("RoomInventoryQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new RoomInventoryQueryHandler(cfg.getComponent(RoomInventoryRepository.class))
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

    private ViewRoomInventoryConfiguration() {
    }
}
