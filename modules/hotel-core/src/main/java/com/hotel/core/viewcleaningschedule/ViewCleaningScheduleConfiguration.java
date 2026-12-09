package com.hotel.core.viewcleaningschedule;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/** Registers the {@code view_cleaning_schedule} slice: one streaming processor feeding the projection, plus the query handler that serves what it built. */
public final class ViewCleaningScheduleConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_CleaningSchedule";

    public static final ModelSlice SLICE = ModelSlice
            .handling("view_cleaning_schedule", "View Cleaning Schedule", ListCleaningSchedule.class)
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "CleaningScheduleProjection",
                        cfg -> new CleaningScheduleProjection(cfg.getComponent(CleaningScheduleRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("CleaningScheduleQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new CleaningScheduleQueryHandler(cfg.getComponent(CleaningScheduleRepository.class)))
                .build();

        return configurer
                .registerQueryHandlingModule(queryHandling)
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
                ));
    }

    private ViewCleaningScheduleConfiguration() {
    }
}
