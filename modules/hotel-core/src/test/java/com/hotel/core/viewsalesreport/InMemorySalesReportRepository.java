package com.hotel.core.viewsalesreport;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The port, held in a map keyed by booking: a redelivered settlement counts once. */
final class InMemorySalesReportRepository implements SalesReportRepository {

    private final Map<UUID, BigDecimal> settled = new ConcurrentHashMap<>();

    @Override
    public void recordSettled(UUID bookingId, BigDecimal totalCharges) {
        settled.putIfAbsent(bookingId, totalCharges);
    }

    @Override
    public Totals totals() {
        return new Totals(settled.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add), settled.size());
    }
}
