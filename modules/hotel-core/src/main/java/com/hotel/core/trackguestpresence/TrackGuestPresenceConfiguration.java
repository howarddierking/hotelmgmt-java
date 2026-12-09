package com.hotel.core.trackguestpresence;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;

import java.time.Clock;

/** Registers the {@code track_guest_presence} slice: one streaming processor feeding the projection. */
public final class TrackGuestPresenceConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_GuestRoster";

    public static final ModelSlice SLICE = ModelSlice
            .handling("track_guest_presence", "Track Guest Presence")
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "GuestRosterProjection",
                        cfg -> new GuestRosterProjection(cfg.getComponent(GuestRosterRepository.class), clock.getZone())
                ))
                .notCustomized();

        return configurer
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
                ));
    }

    private TrackGuestPresenceConfiguration() {
    }
}
