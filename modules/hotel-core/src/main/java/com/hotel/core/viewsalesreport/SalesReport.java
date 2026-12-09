package com.hotel.core.viewsalesreport;

import java.math.BigDecimal;

/** The Sales Report: what guests have paid for their stays, over every settled folio. */
public record SalesReport(BigDecimal totalRevenue, int transactionCount, BigDecimal averageBookingValue) {
}
