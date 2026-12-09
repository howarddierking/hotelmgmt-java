package com.hotel.core.trackfolio;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.FolioSent;
import com.hotel.core.events.FolioSettled;
import com.hotel.core.events.FolioSettlementFailed;
import com.hotel.core.events.RoomBooked;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.instant;
import static com.hotel.core.trackfolio.Folio.Status.BOOKED;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_IN;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_OUT;
import static com.hotel.core.trackfolio.Folio.Status.SENT;
import static com.hotel.core.trackfolio.Folio.Status.SETTLED;
import static com.hotel.core.trackfolio.Folio.Status.SETTLEMENT_FAILED;
import static org.assertj.core.api.Assertions.assertThat;

/** The track-folio slice, transcribed from the event model. */
class TrackFolioTest {

    private static final String ADA = "ada@example.com";

    private final InMemoryFolioRepository repository = new InMemoryFolioRepository();
    private final FolioProjection projection = new FolioProjection(repository);

    @Test
    void opensAFolioAtThePriceOfTheBooking() {
        projection.on(twoNights());

        assertThat(folio())
                .extracting(Folio::bookingId, Folio::email, Folio::roomNumber, Folio::nightlyRate,
                        Folio::nightsCharged, Folio::totalCharges, Folio::holdAmount, Folio::status)
                .containsExactly(BK_001, ADA, 101, money("180.00"), 2, money("360.00"), money("270.00"), BOOKED);
    }

    @Test
    void recordsTheGuestsNameAtCheckIn() {
        projection.on(twoNights());
        projection.on(checkedIn());

        assertThat(folio()).extracting(Folio::bookingId, Folio::guestName, Folio::status)
                .containsExactly(BK_001, "Ada Lovelace", CHECKED_IN);
    }

    @Test
    void isDueForSettlementOnceTheGuestChecksOut() {
        projection.on(twoNights());
        projection.on(checkedIn());
        projection.on(checkedOut("2026-09-12T09:15:00Z"));

        assertThat(folio().status()).isEqualTo(CHECKED_OUT);
        assertThat(repository.withStatus(CHECKED_OUT)).extracting(Folio::bookingId).containsExactly(BK_001);
    }

    @Test
    void showsTheSettledCharges() {
        projection.on(new RoomBooked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-14"), "tok-visa-4242",
                money("180.00"), money("720.00"), money("540.00"), "auth-001", INSTANT));
        projection.on(checkedIn());
        projection.on(checkedOut("2026-09-11T08:00:00Z"));
        projection.on(new FolioSettled(BK_001, 1, money("180.00"), money("180.00"), money("0.00"), money("360.00"),
                INSTANT));

        assertThat(folio())
                .extracting(Folio::bookingId, Folio::nightsCharged, Folio::totalCharges, Folio::capturedAmount,
                        Folio::chargedAmount, Folio::status)
                .containsExactly(BK_001, 1, money("180.00"), money("180.00"), money("0.00"), SETTLED);
    }

    @Test
    void flagsAFailedSettlement() {
        projection.on(twoNights());
        projection.on(checkedIn());
        projection.on(checkedOut("2026-09-12T09:15:00Z"));
        projection.on(new FolioSettlementFailed(BK_001, money("270.00"), "Card declined", INSTANT));

        assertThat(folio().status()).isEqualTo(SETTLEMENT_FAILED);
    }

    @Test
    void showsThatTheFolioWasSent() {
        projection.on(twoNights());
        projection.on(checkedIn());
        projection.on(checkedOut("2026-09-12T09:15:00Z"));
        projection.on(new FolioSettled(BK_001, 2, money("360.00"), money("270.00"), money("90.00"), money("0.00"),
                INSTANT));
        projection.on(new FolioSent(BK_001, ADA, "msg-synthetic", INSTANT));

        assertThat(folio().status()).isEqualTo(SENT);
    }

    // ---------------------------------------------------------------- binding guards

    /** A redelivered checkout must not pull a settled folio back to due, or it would be charged twice. */
    @Test
    void aRedeliveredCheckoutDoesNotReopenASettledFolio() {
        var checkout = checkedOut("2026-09-12T09:15:00Z");
        projection.on(twoNights());
        projection.on(checkedIn());
        projection.on(checkout);
        projection.on(new FolioSettled(BK_001, 2, money("360.00"), money("270.00"), money("90.00"), money("0.00"),
                INSTANT));
        projection.on(checkout);

        assertThat(folio().status()).isEqualTo(SETTLED);
        assertThat(repository.withStatus(CHECKED_OUT)).isEmpty();
    }

    @Test
    void aRedeliveredBookingDoesNotResetTheFolio() {
        var booking = twoNights();
        projection.on(booking);
        projection.on(checkedIn());
        projection.on(booking);

        assertThat(folio().status()).isEqualTo(CHECKED_IN);
    }

    /** A guest checked out by the automation may never have had their check-in reach the folio first. */
    @Test
    void aCheckoutStraightFromBookedIsStillDue() {
        projection.on(twoNights());
        projection.on(checkedOut("2026-09-12T09:15:00Z"));

        assertThat(folio().status()).isEqualTo(CHECKED_OUT);
    }

    private Folio folio() {
        return repository.get(BK_001);
    }

    private static RoomBooked twoNights() {
        return new RoomBooked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12"), "tok-visa-4242",
                money("180.00"), money("360.00"), money("270.00"), "auth-001", INSTANT);
    }

    private static CheckedIn checkedIn() {
        return new CheckedIn(BK_001, ADA, "Ada Lovelace", ROOM, CHECK_OUT, INSTANT);
    }

    private static CheckedOut checkedOut(String at) {
        return new CheckedOut(BK_001, ROOM, ADA, CHECK_OUT, instant(at));
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }

}
