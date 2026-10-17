package com.hotel.core.trackavailabilityhorizon;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;

/** Registers the {@code track_availability_horizon} slice: one streaming processor feeding the projection. */
public final class TrackAvailabilityHorizonConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_AvailabilityHorizon";

    public static final ModelSlice SLICE = ModelSlice
            .handling("track_availability_horizon", "Track Availability Horizon")
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "AvailabilityHorizonProjection",
                        cfg -> new AvailabilityHorizonProjection(cfg.getComponent(AvailabilityHorizonRepository.class))
                ))
                .notCustomized();

        return configurer.messaging(messaging -> messaging.eventProcessing(
                eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
        ));
    }

    private TrackAvailabilityHorizonConfiguration() {
    }
}
