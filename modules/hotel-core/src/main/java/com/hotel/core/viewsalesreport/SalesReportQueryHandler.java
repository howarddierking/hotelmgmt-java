package com.hotel.core.viewsalesreport;

import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Answers the Sales Report UI. {@code averageBookingValue} is {@code totalRevenue} divided by
 * {@code transactionCount}, rounded to the cent. Until the first folio is settled there is no report.
 */
record SalesReportQueryHandler(SalesReportRepository repository) {

    @QueryHandler
    ViewSalesReport.Result handle(ViewSalesReport query) {
        var totals = repository.totals();
        if (totals.transactionCount() == 0) {
            return new ViewSalesReport.Result(null);
        }
        BigDecimal revenue = totals.totalRevenue().setScale(2, RoundingMode.HALF_UP);
        BigDecimal average = revenue.divide(BigDecimal.valueOf(totals.transactionCount()), 2, RoundingMode.HALF_UP);
        return new ViewSalesReport.Result(new SalesReport(revenue, totals.transactionCount(), average));
    }
}
