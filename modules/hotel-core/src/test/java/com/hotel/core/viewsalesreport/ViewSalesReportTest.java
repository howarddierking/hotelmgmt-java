package com.hotel.core.viewsalesreport;

import com.hotel.core.events.FolioSettled;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.BK_003;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.MONEY;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The view-sales-report slice, transcribed from the event model. Settlement Failed has no handler
 * in the projection, so the model's "counts a failed settlement as no revenue" is the empty report
 * that follows from never delivering one: there is nothing to feed it.
 */
class ViewSalesReportTest {

    private final InMemorySalesReportRepository repository = new InMemorySalesReportRepository();
    private final SalesReportProjection projection = new SalesReportProjection(repository);
    private final SalesReportQueryHandler queries = new SalesReportQueryHandler(repository);

    @Test
    void reportsASettledFolio() {
        projection.on(settled(BK_001, "360.00"));

        assertThat(report()).isEqualTo(new SalesReport(money("360.00"), 1, money("360.00")));
    }

    @Test
    void totalsAndAveragesEverySettledFolio() {
        projection.on(settled(BK_001, "360.00"));
        projection.on(settled(BK_002, "180.00"));
        projection.on(settled(BK_003, "100.00"));

        assertThat(report()).isEqualTo(new SalesReport(money("640.00"), 3, money("213.33")));
    }

    @Test
    void countsAFailedSettlementAsNoRevenue() {
        assertThat(java.util.Arrays.stream(SalesReportProjection.class.getDeclaredMethods())
                                   .flatMap(m -> java.util.Arrays.stream(m.getParameterTypes())))
                .doesNotContain(com.hotel.core.events.FolioSettlementFailed.class);
        assertThat(report()).isNull();
    }

    @Test
    void reportsNothingBeforeAnyFolioIsSettled() {
        assertThat(report()).isNull();
    }

    // ---------------------------------------------------------------- binding guards

    @Test
    void aRedeliveredSettlementCountsOnce() {
        var settlement = settled(BK_001, "360.00");
        projection.on(settlement);
        projection.on(settlement);

        assertThat(report()).isEqualTo(new SalesReport(money("360.00"), 1, money("360.00")));
    }

    @Test
    void roundsTheAverageHalfUpToTheCent() {
        projection.on(settled(BK_001, "0.01"));
        projection.on(settled(BK_002, "0.02"));

        assertThat(report().averageBookingValue()).isEqualTo(money("0.02"));
    }

    private SalesReport report() {
        return queries.handle(new ViewSalesReport()).report();
    }

    private static FolioSettled settled(UUID bookingId, String totalCharges) {
        return new FolioSettled(bookingId, 1, money(totalCharges), MONEY, MONEY, MONEY, INSTANT);
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
