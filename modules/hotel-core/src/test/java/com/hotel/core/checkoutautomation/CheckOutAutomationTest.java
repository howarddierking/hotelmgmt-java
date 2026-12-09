package com.hotel.core.checkoutautomation;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
import com.hotel.core.trackguestpresence.GuestRosterEntry;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.NAME;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.instant;
import static com.hotel.core.Synthetic.now;
import static com.hotel.core.Synthetic.refusedWith;
import static com.hotel.core.Synthetic.stop;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The check-out-automation slice, transcribed from the event model. The automation's cases run
 * its selection over Guest Roster rows at the model's {@code clock["Now"]}; the command's cases
 * run the handler in a fixture whose clock is that time, in UTC.
 */
class CheckOutAutomationTest {

    private static final String ADA = "ada@example.com";
    private static final Instant SYNTHETIC_CHECKED_IN_AT = INSTANT;

    private AxonTestFixture fixture;

    @AfterEach
    void tearDown() {
        stop(fixture);
    }

    // ---------------------------------------------------------------- the automation

    @Test
    void checksOutAGuestWhoIsAwayAnHourAfterCheckoutTime() {
        assertThat(CheckOutAutomation.due(List.of(roster(false)), instant("2026-09-12T11:00:00Z")))
                .containsExactly(new CheckOutDepartedGuest(BK_001, ADA));
    }

    @Test
    void leavesAGuestWhoIsStillAtTheHotel() {
        assertThat(CheckOutAutomation.due(List.of(roster(true)), instant("2026-09-12T11:30:00Z"))).isEmpty();
    }

    @Test
    void leavesAnAwayGuestUntilAnHourAfterCheckoutTime() {
        assertThat(CheckOutAutomation.due(List.of(roster(false)), instant("2026-09-12T10:59:00Z"))).isEmpty();
    }

    // ---------------------------------------------------------------- the command

    @Test
    void checksOutADepartedGuest() {
        at("2026-09-12T11:00:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .events(new CheckedOut(BK_001, 101, ADA, date("2026-09-12"), instant("2026-09-12T11:00:00Z")));
    }

    @Test
    void doesNothingWhenTheGuestHasComeBack() {
        at("2026-09-12T11:30:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT)).event(new GuestArrivedAtHotel(ADA, INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void doesNothingBeforeTheDeadline() {
        at("2026-09-12T10:59:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void doesNothingForAGuestAwayBeforeTheLastDay() {
        at("2026-09-11T11:30:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void doesNothingForABookingAlreadyCheckedOut() {
        at("2026-09-12T11:30:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .event(new CheckedOut(BK_001, ROOM, ADA, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void refusesABookingThatWasNeverCheckedIn() {
        at("2026-09-12T11:30:00Z").given()
               .noPriorActivity()
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("not-checked-in"));
    }

    // ---------------------------------------------------------------- binding guards

    /** The deadline is 11:00 on the hotel's clock: 11:00 UTC is only 06:00 in Chicago. */
    @Test
    void theDeadlineIsReadInTheHotelsTimeZone() {
        fixture = HotelTestFixture.slice(c -> CheckOutAutomationConfiguration.configure(c,
                java.time.Clock.fixed(instant("2026-09-12T11:00:00Z"), ZoneId.of("America/Chicago"))));
        fixture.given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    /** Another booking's checkout doesn't count as this one's (INV-3). */
    @Test
    void anotherBookingsCheckoutDoesNotCount() {
        at("2026-09-12T11:00:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel(ADA, INSTANT))
               .event(new CheckedOut(BK_002, ROOM, ADA, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .events(new CheckedOut(BK_001, 101, ADA, date("2026-09-12"), instant("2026-09-12T11:00:00Z")));
    }

    /** Another guest leaving doesn't make this one departed. */
    @Test
    void anotherGuestsDepartureDoesNotCount() {
        at("2026-09-12T11:00:00Z").given()
               .event(checkedIn()).event(new GuestLeftHotel("grace@example.com", INSTANT))
               .when()
               .command(new CheckOutDepartedGuest(BK_001, ADA))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void rejectsACommandWithNoBookingId() {
        assertThatThrownBy(() -> new CheckOutDepartedGuest(null, ADA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    @Test
    void rejectsACommandWithNoEmail() {
        assertThatThrownBy(() -> new CheckOutDepartedGuest(BK_001, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    private AxonTestFixture at(String instant) {
        fixture = HotelTestFixture.slice(c -> CheckOutAutomationConfiguration.configure(c, now(instant)));
        return fixture;
    }

    private static CheckedIn checkedIn() {
        return new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-12"), SYNTHETIC_CHECKED_IN_AT);
    }

    private static GuestRosterEntry roster(boolean isPresent) {
        return new GuestRosterEntry(BK_001, ADA, NAME, ROOM, SYNTHETIC_CHECKED_IN_AT,
                instant("2026-09-12T10:00:00Z"), isPresent);
    }
}
