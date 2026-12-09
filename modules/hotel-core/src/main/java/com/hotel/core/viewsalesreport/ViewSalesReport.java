package com.hotel.core.viewsalesreport;

import org.jspecify.annotations.Nullable;

/** The Sales Report UI's question: how much has the hotel taken in? */
public record ViewSalesReport() {

    /** {@code report} is null until the first folio is settled: there is nothing to report. */
    public record Result(@Nullable SalesReport report) {
    }
}
