package com.hotel.core.viewbookinglookup;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.eventhandling.configuration.EventProcessorModule;
import org.axonframework.messaging.queryhandling.configuration.QueryHandlingModule;

/** Registers the {@code view_booking_lookup} slice: one streaming processor feeding the projection, plus the query handler that serves what it built. */
public final class ViewBookingLookupConfiguration {

    /** Processor name, and therefore the key its tracking token is stored under. Permanent. */
    public static final String PROCESSOR_NAME = "Projection_BookingLookup";

    public static final ModelSlice SLICE = ModelSlice
            .handling("view_booking_lookup", "View Booking Lookup", LookUpBookingRoom.class)
            .runningProcessor(PROCESSOR_NAME);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var projectionProcessor = EventProcessorModule
                .pooledStreaming(PROCESSOR_NAME)
                .eventHandlingComponents(components -> components.autodetected(
                        "BookingLookupProjection",
                        cfg -> new BookingLookupProjection(cfg.getComponent(BookingLookupRepository.class))
                ))
                .notCustomized();

        var queryHandling = QueryHandlingModule
                .named("BookingLookupQueries")
                .queryHandlers()
                .autodetectedQueryHandlingComponent(
                        cfg -> new BookingLookupQueryHandler(cfg.getComponent(BookingLookupRepository.class)))
                .build();

        return configurer
                .registerQueryHandlingModule(queryHandling)
                .messaging(messaging -> messaging.eventProcessing(
                        eventProcessing -> eventProcessing.pooledStreaming(ps -> ps.processor(projectionProcessor))
                ));
    }

    private ViewBookingLookupConfiguration() {
    }
}
