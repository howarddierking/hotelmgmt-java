package com.hotel.api.sales;

import com.hotel.core.viewsalesreport.ViewSalesReport;
import io.javalin.config.RoutesConfig;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/** HTTP surface for the {@code view_sales_report} slice. */
public final class SalesReportRoutes {

    /** {@code report} is null until the first folio is settled: there is nothing to report yet. */
    record SalesReportResponse(@Nullable Report report) {
    }

    record Report(BigDecimal totalRevenue, int transactionCount, BigDecimal averageBookingValue) {
    }

    private final QueryGateway queryGateway;

    public SalesReportRoutes(QueryGateway queryGateway) {
        this.queryGateway = queryGateway;
    }

    public void register(RoutesConfig routes) {
        routes.get("/api/sales-report", ctx -> {
            var result = queryGateway.query(new ViewSalesReport(), ViewSalesReport.Result.class).join();
            var report = result.report();
            ctx.json(new SalesReportResponse(report == null ? null
                    : new Report(report.totalRevenue(), report.transactionCount(), report.averageBookingValue())));
        });
    }
}
