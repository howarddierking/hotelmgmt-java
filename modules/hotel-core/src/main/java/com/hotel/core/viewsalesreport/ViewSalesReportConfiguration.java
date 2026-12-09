package com.hotel.core.viewsalesreport;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/** Registers the {@code view_sales_report} slice: one streaming processor feeding the projection, plus the query handler that serves what it built. */
public final class ViewSalesReportConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_SalesReport";

    public static final ModelSlice SLICE = ModelSlice
            .handling("view_sales_report", "View Sales Report", ViewSalesReport.class)
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "SalesReportProjection",
                        cfg -> new SalesReportProjection(cfg.getComponent(SalesReportRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("SalesReportQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new SalesReportQueryHandler(cfg.getComponent(SalesReportRepository.class)))
                .build();

        return configurer
                .registerQueryHandlingModule(queryHandling)
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
                ));
    }

    private ViewSalesReportConfiguration() {
    }
}
