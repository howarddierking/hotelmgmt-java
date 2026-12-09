package com.hotel.core.trackfolio;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;

/** Registers the {@code track_folio} slice: one streaming processor feeding the projection. */
public final class TrackFolioConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_Folio";

    public static final ModelSlice SLICE = ModelSlice
            .handling("track_folio", "Track Folio")
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "FolioProjection",
                        cfg -> new FolioProjection(cfg.getComponent(FolioRepository.class))
                ))
                .notCustomized();

        return configurer
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
                ));
    }

    private TrackFolioConfiguration() {
    }
}
