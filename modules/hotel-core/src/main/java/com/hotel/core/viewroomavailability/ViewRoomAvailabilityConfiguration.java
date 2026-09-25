package com.hotel.core.viewroomavailability;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/**
 * Wires the slice: one streaming processor feeding the projection, plus the query handler that
 * serves what it built.
 *
 * <p>The repository is resolved from the component registry rather than constructed here — the
 * composition root decides whether that is the Postgres adapter or an in-memory one, and the
 * domain never learns which.
 *
 * <p>This processor has its own tracking token, so a stall here delays the Booking Screen and
 * blocks nothing on the write side.
 */
public final class ViewRoomAvailabilityConfiguration {

    /**
     * Processor name, and therefore the key its tracking token is stored under.
     *
     * <p><strong>Permanent.</strong> Renaming it does not migrate the token — it silently starts a
     * new processor from the beginning of the stream, which for a projection that trims rows is a
     * good deal more exciting than it sounds.
     */
    public static final String PROCESSOR_NAME = "Projection_RoomAvailability";

    public static final ModelSlice SLICE = ModelSlice
            .handling("view_room_availability", "View Room Availability", FindAvailableRooms.class)
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "RoomAvailabilityProjection",
                        cfg -> new RoomAvailabilityProjection(
                                cfg.getComponent(RoomAvailabilityRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("RoomAvailabilityQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new RoomAvailabilityQueryHandler(
                                cfg.getComponent(RoomAvailabilityRepository.class))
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

    private ViewRoomAvailabilityConfiguration() {
    }
}
