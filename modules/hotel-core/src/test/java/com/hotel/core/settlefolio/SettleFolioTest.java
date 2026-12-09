package com.hotel.core.settlefolio;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.FolioSettled;
import com.hotel.core.events.FolioSettlementFailed;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.services.PaymentGateway;
import com.hotel.core.services.StubPaymentGateway;
import com.hotel.core.trackfolio.Folio;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.CHECK_IN;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.EMAIL;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.MONEY;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.instant;
import static com.hotel.core.Synthetic.now;
import static com.hotel.core.Synthetic.refusedWith;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The settle-folio slice, transcribed from the event model. The model's {@code response[...]}s
 * are the stub gateway's replies (TR-6): a call the test gives no reply for fails it. The model
 * gives no clock, so the fixture's is a synthetic one in UTC, the zone the model's times read in;
 * settledAt and failedAt are whatever it reads.
 */
class SettleFolioTest {

    private static final String ADA = "ada@example.com";
    private static final Instant NOW = INSTANT;

    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(c -> SettleFolioConfiguration.configure(
                c.componentRegistry(r -> r.registerComponent(PaymentGateway.class, cfg -> gateway)),
                now(NOW.toString())));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    // ---------------------------------------------------------------- the Folio Settler

    @Test
    void settlesAFolioThatHasBeenCheckedOut() {
        assertThat(FolioSettler.due(List.of(folio(Folio.Status.CHECKED_OUT)))).containsExactly(new SettleFolio(BK_001));
    }

    @Test
    void leavesAFolioThatIsAlreadySettled() {
        assertThat(FolioSettler.due(List.of(folio(Folio.Status.SETTLED)))).isEmpty();
    }

    @Test
    void leavesAFolioWhoseSettlementFailed() {
        assertThat(FolioSettler.due(List.of(folio(Folio.Status.SETTLEMENT_FAILED)))).isEmpty();
    }

    // ---------------------------------------------------------------- the command

    @Test
    void capturesTheHoldAndChargesTheRest() {
        gateway.respondToCaptureHold(captured()).respondToChargeCard(charged());
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettled(BK_001, 2, money("360.00"), money("270.00"), money("90.00"), money("0.00"), NOW));
        assertThat(gateway.captureHoldRequests)
                .containsExactly(new PaymentGateway.CaptureHold("auth-001", money("270.00")));
        assertThat(gateway.chargeCardRequests)
                .containsExactly(new PaymentGateway.ChargeCard("tok-visa-4242", money("90.00")));
    }

    @Test
    void chargesOnlyTheNightsStayedAfterAnEarlyCheckout() {
        gateway.respondToCaptureHold(captured());
        fixture.given()
               .event(new RoomBooked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-14"), "tok-visa-4242",
                       money("180.00"), money("720.00"), money("540.00"), "auth-001", INSTANT))
               .event(checkedOut("2026-09-11T08:00:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettled(BK_001, 1, money("180.00"), money("180.00"), money("0.00"), money("360.00"), NOW));
        assertThat(gateway.chargeCardRequests).isEmpty();
    }

    @Test
    void chargesOneNightForASameDayCheckout() {
        gateway.respondToCaptureHold(captured());
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-10T22:00:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettled(BK_001, 1, money("180.00"), money("180.00"), money("0.00"), money("90.00"), NOW));
    }

    @Test
    void chargesNoMoreThanTheNightsBooked() {
        gateway.respondToCaptureHold(captured()).respondToChargeCard(charged());
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-13T11:00:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettled(BK_001, 2, money("360.00"), money("270.00"), money("90.00"), money("0.00"), NOW));
    }

    @Test
    void recordsAFailedCapture() {
        gateway.respondToCaptureHold(new PaymentGateway.CaptureHold.Reply(false, "Authorization expired"));
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettlementFailed(BK_001, money("0.00"), "Authorization expired", NOW));
        assertThat(gateway.chargeCardRequests).isEmpty();
    }

    @Test
    void recordsADeclinedChargeAfterTheHoldWasCaptured() {
        gateway.respondToCaptureHold(captured())
               .respondToChargeCard(new PaymentGateway.ChargeCard.Reply(false, "Card declined"));
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettlementFailed(BK_001, money("270.00"), "Card declined", NOW));
    }

    @Test
    void doesNothingForAFolioAlreadySettled() {
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .event(new FolioSettled(BK_001, 2, money("360.00"), money("270.00"), money("90.00"), money("0.00"), INSTANT))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .noEvents();
        assertThat(gateway.captureHoldRequests).isEmpty();
    }

    @Test
    void doesNothingAfterAFailedSettlement() {
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .event(new FolioSettlementFailed(BK_001, money("0.00"), "Authorization expired", INSTANT))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .noEvents();
        assertThat(gateway.captureHoldRequests).isEmpty();
    }

    @Test
    void refusesABookingThatHasntBeenCheckedOut() {
        fixture.given()
               .event(twoNights())
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("not-checked-out"));
        assertThat(gateway.captureHoldRequests).isEmpty();
    }

    // ---------------------------------------------------------------- binding guards

    /** A gateway that declines without saying why still leaves a reason on the event. */
    @Test
    void aDeclineWithNoReasonIsRecordedAsDeclined() {
        gateway.respondToCaptureHold(new PaymentGateway.CaptureHold.Reply(false, null));
        fixture.given()
               .event(twoNights()).event(checkedOut("2026-09-12T09:15:00Z"))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .success()
               .events(new FolioSettlementFailed(BK_001, money("0.00"), "Declined", NOW));
    }

    /** Another booking's checkout doesn't make this one settleable (INV-3). */
    @Test
    void anotherBookingsCheckoutDoesNotCount() {
        fixture.given()
               .event(twoNights())
               .event(new CheckedOut(com.hotel.core.Synthetic.BK_002, ROOM, EMAIL, CHECK_OUT, INSTANT))
               .when()
               .command(new SettleFolio(BK_001))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("not-checked-out"));
    }

    @Test
    void rejectsASettlementWithNoBookingId() {
        assertThatThrownBy(() -> new SettleFolio(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    private static RoomBooked twoNights() {
        return new RoomBooked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12"), "tok-visa-4242",
                money("180.00"), money("360.00"), money("270.00"), "auth-001", INSTANT);
    }

    private static CheckedOut checkedOut(String at) {
        return new CheckedOut(BK_001, ROOM, ADA, CHECK_OUT, instant(at));
    }

    private static PaymentGateway.CaptureHold.Reply captured() {
        return new PaymentGateway.CaptureHold.Reply(true, null);
    }

    private static PaymentGateway.ChargeCard.Reply charged() {
        return new PaymentGateway.ChargeCard.Reply(true, null);
    }

    private static Folio folio(String status) {
        return new Folio(BK_001, EMAIL, null, ROOM, CHECK_IN, CHECK_OUT, MONEY, 1, MONEY, MONEY, null, null, status);
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
