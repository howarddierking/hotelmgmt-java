package com.hotel.core.checkin;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomReadied;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.DomainRuleViolatedException;
import org.axonframework.test.fixture.AxonTestFixture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The check-in slice, transcribed from the event model.
 *
 * <p>The model states today's date with a {@code clock["Today"]} given. Here that is the fixture's
 * clock: each test builds the fixture for its own day. The model's {@code "bk-001"} is a placeholder
 * for a booking id, not a UUID, so fixed UUIDs stand in for it.
 */
class CheckInTest {

    private static final UUID BK_001 = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    private static final UUID BK_404 = UUID.fromString("00000000-0000-0000-0000-00000000b404");
    private static final String ADA = "ada@example.com";
    private static final String GRACE = "grace@example.com";

    /** Filled in where the model's test declarations name no value. */
    private static final Instant SYNTHETIC_BOOKED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant SYNTHETIC_CHECKED_IN_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant SYNTHETIC_CHECKED_OUT_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final String SYNTHETIC_CARD = "tok-synthetic";
    private static final BigDecimal SYNTHETIC_MONEY = new BigDecimal("100.00");
    private static final String SYNTHETIC_AUTHORIZATION = "auth-synthetic";
    private static final String SYNTHETIC_CLEANER = "Synthetic Cleaner";
    private static final LocalDate SYNTHETIC_CHECK_OUT = LocalDate.parse("2026-01-02");

    private static final UUID BK_002 = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    private static final LocalDate CHECK_OUT = LocalDate.parse("2026-09-12");

    private @Nullable AxonTestFixture fixture;
    private Instant now = Instant.EPOCH;

    @AfterEach
    void tearDown() {
        // The constructor guards build no fixture.
        if (fixture != null) {
            fixture.stop();
        }
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void checksInAGuestOnTheFirstDayOfTheirStay() {
        today("2026-09-10").given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .success()
               .resultMessagePayload(new CheckedInGuest("Ada Lovelace", 101))
               .events(new CheckedIn(BK_001, ADA, "Ada Lovelace", 101, CHECK_OUT, now));
    }

    @Test
    void checksInOnALaterNightOfTheStay() {
        today("2026-09-11").given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .success()
               .events(new CheckedIn(BK_001, ADA, "Ada Lovelace", 101, CHECK_OUT, now));
    }

    @Test
    void refusesABookingThatDoesntExist() {
        today("2026-09-10").given()
               .event(ada())
               .when()
               .command(new CheckIn(BK_404, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void refusesAnEmailThatIsntTheBookings() {
        today("2026-09-10").given()
               .event(booking()).event(ada()).event(new Registered("Grace Hopper", GRACE))
               .when()
               .command(new CheckIn(BK_001, GRACE, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void refusesASecondCheckIn() {
        today("2026-09-10").given()
               .event(booking()).event(ada())
               .event(new CheckedIn(BK_001, ADA, "Ada Lovelace", 101, CHECK_OUT, SYNTHETIC_CHECKED_IN_AT))
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("already-checked-in"));
    }

    @Test
    void refusesACheckInBeforeTheStayBegins() {
        today("2026-09-09").given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("too-early-to-check-in"));
    }

    @Test
    void refusesACheckInOnTheCheckoutDay() {
        today("2026-09-12").given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("stay-ended"));
    }

    @Test
    void refusesARoomNumberThatIsntTheBookings() {
        today("2026-09-10").given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 102))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void refusesARoomStillBeingCleaned() {
        today("2026-09-12").given()
               .event(secondBooking()).event(ada())
               .event(new CheckedOut(BK_001, 101, ADA, SYNTHETIC_CHECK_OUT, SYNTHETIC_CHECKED_OUT_AT))
               .when()
               .command(new CheckIn(BK_002, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-ready"));
    }

    @Test
    void checksInOnceTheRoomHasBeenCleaned() {
        today("2026-09-12").given()
               .event(secondBooking()).event(ada())
               .event(new CheckedOut(BK_001, 101, ADA, SYNTHETIC_CHECK_OUT, SYNTHETIC_CHECKED_OUT_AT))
               .event(new RoomReadied(101, SYNTHETIC_CLEANER, SYNTHETIC_CHECKED_OUT_AT))
               .when()
               .command(new CheckIn(BK_002, ADA, 101))
               .then()
               .success()
               .events(new CheckedIn(BK_002, ADA, "Ada Lovelace", 101, LocalDate.parse("2026-09-14"), now));
    }

    // ---------------------------------------------------------------- binding guards

    /** A checkout of another room doesn't make this one need cleaning (INV-3). */
    @Test
    void anotherRoomsCheckoutDoesNotBlockThisRoom() {
        today("2026-09-12").given()
               .event(secondBooking()).event(ada())
               .event(new CheckedOut(BK_001, 102, ADA, SYNTHETIC_CHECK_OUT, SYNTHETIC_CHECKED_OUT_AT))
               .when()
               .command(new CheckIn(BK_002, ADA, 101))
               .then()
               .success()
               .events(new CheckedIn(BK_002, ADA, "Ada Lovelace", 101, LocalDate.parse("2026-09-14"), now));
    }

    /** A later checkout after a readying needs cleaning again. */
    @Test
    void aCheckoutAfterTheLastReadyingNeedsCleaningAgain() {
        today("2026-09-12").given()
               .event(secondBooking()).event(ada())
               .event(new RoomReadied(101, SYNTHETIC_CLEANER, SYNTHETIC_CHECKED_OUT_AT))
               .event(new CheckedOut(BK_001, 101, ADA, SYNTHETIC_CHECK_OUT, SYNTHETIC_CHECKED_OUT_AT))
               .when()
               .command(new CheckIn(BK_002, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-ready"));
    }

    /**
     * "Today" is the hotel's date, not UTC's. At 03:00 UTC on the 10th it is still the evening of
     * the 9th in Chicago, so a Chicago hotel's guest is too early.
     */
    @Test
    void todayIsTheHotelsDateNotUtcs() {
        now = Instant.parse("2026-09-10T03:00:00Z");
        fixture = HotelTestFixture.slice(configurer ->
                CheckInConfiguration.configure(configurer, Clock.fixed(now, ZoneId.of("America/Chicago"))));
        fixture.given()
               .event(booking()).event(ada())
               .when()
               .command(new CheckIn(BK_001, ADA, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("too-early-to-check-in"));
    }

    /** A wrong email must not reveal that the booking was already checked in. */
    @Test
    void aWrongEmailIsNotFoundEvenWhenAlreadyCheckedIn() {
        today("2026-09-10").given()
               .event(booking()).event(ada()).event(new Registered("Grace Hopper", GRACE))
               .event(new CheckedIn(BK_001, ADA, "Ada Lovelace", 101, CHECK_OUT, SYNTHETIC_CHECKED_IN_AT))
               .when()
               .command(new CheckIn(BK_001, GRACE, 101))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void rejectsACheckInWithNoBookingId() {
        assertThatThrownBy(() -> new CheckIn(null, ADA, 101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    @Test
    void rejectsACheckInWithNoEmail() {
        assertThatThrownBy(() -> new CheckIn(BK_001, " ", 101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    // ---------------------------------------------------------------- helpers

    /** The model's {@code clock["Today"]}: the fixture's clock reads midday on that date, in UTC. */
    private AxonTestFixture today(String date) {
        now = LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC);
        fixture = HotelTestFixture.slice(configurer ->
                CheckInConfiguration.configure(configurer, Clock.fixed(now, ZoneOffset.UTC)));
        return fixture;
    }

    private static RoomBooked booking() {
        return new RoomBooked(BK_001, 101, ADA, LocalDate.parse("2026-09-10"), CHECK_OUT,
                SYNTHETIC_CARD, SYNTHETIC_MONEY, SYNTHETIC_MONEY, SYNTHETIC_MONEY, SYNTHETIC_AUTHORIZATION,
                SYNTHETIC_BOOKED_AT);
    }

    private static RoomBooked secondBooking() {
        return new RoomBooked(BK_002, 101, ADA, LocalDate.parse("2026-09-12"), LocalDate.parse("2026-09-14"),
                SYNTHETIC_CARD, SYNTHETIC_MONEY, SYNTHETIC_MONEY, SYNTHETIC_MONEY, SYNTHETIC_AUTHORIZATION,
                SYNTHETIC_BOOKED_AT);
    }

    private static Registered ada() {
        return new Registered("Ada Lovelace", ADA);
    }

    private static Consumer<Throwable> refusedWith(String code) {
        return exception -> assertThat(DomainRuleViolatedException.violationOf(exception))
                .isNotNull()
                .extracting(violation -> violation.code())
                .isEqualTo(code);
    }
}
