package com.hotel.core.trackbookingwindow;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;

/** Registers the {@code track_booking_window} slice: one streaming processor feeding the projection. */
public final class TrackBookingWindowConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_BookingWindow";

    public static final ModelSlice SLICE = ModelSlice
            .handling("track_booking_window", "Track Booking Window")
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "BookingWindowProjection",
                        cfg -> new BookingWindowProjection(cfg.getComponent(BookingWindowRepository.class))
                ))
                .notCustomized();

        return configurer.messaging(messaging -> messaging.eventProcessing(
                eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
        ));
    }

    private TrackBookingWindowConfiguration() {
    }
}
