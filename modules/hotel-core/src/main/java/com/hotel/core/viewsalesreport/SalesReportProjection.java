package com.hotel.core.viewsalesreport;

import com.hotel.core.events.FolioSettled;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/** Builds the Sales Report from every Folio Settled. A failed settlement has taken no payment, and doesn't count. */
class SalesReportProjection {

    private final SalesReportRepository repository;

    SalesReportProjection(SalesReportRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(FolioSettled event) {
        repository.recordSettled(event.bookingId(), event.totalCharges());
    }
}
