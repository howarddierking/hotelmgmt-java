package com.hotel.core.viewsalesreport;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Port for the Sales Report read model.
 *
 * <p>The report is a single row, but it is stored as one entry per settled folio and totalled on
 * read: a total that a redelivered Folio Settled added to twice would overstate the revenue, and an
 * entry per booking can be recorded idempotently. The arithmetic the model states (the average,
 * rounded to the cent) stays in the domain.
 */
public interface SalesReportRepository {

    /** Records a settled folio's charges unless the booking is already recorded. */
    void recordSettled(UUID bookingId, BigDecimal totalCharges);

    /** The sum of every recorded folio's charges, and how many there are. */
    Totals totals();

    record Totals(BigDecimal totalRevenue, int transactionCount) {
    }
}
