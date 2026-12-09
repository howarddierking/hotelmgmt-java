package com.hotel.core.checkout;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_404;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.NAME;
import static com.hotel.core.Synthetic.booked;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.now;
import static com.hotel.core.Synthetic.refusedWith;
import static com.hotel.core.Synthetic.stop;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The check-out slice, transcribed from the event model. The model's {@code clock["Now"]} is the
 * fixture's clock; tests without one get a synthetic time that nothing turns on.
 */
class CheckOutTest {

    private static final String ADA = "ada@example.com";
    private static final String SYNTHETIC_NOW = "2026-01-01T00:00:00Z";

    private AxonTestFixture fixture;

    @AfterEach
    void tearDown() {
        stop(fixture);
    }

    @Test
    void checksOutAGuestOnTheirCheckOutDay() {
        at("2026-09-12T09:15:00Z").given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12")))
               .event(new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOut(BK_001, ADA))
               .then()
               .success()
               .events(new CheckedOut(BK_001, 101, ADA, date("2026-09-12"), Instant.parse("2026-09-12T09:15:00Z")));
    }

    @Test
    void checksOutAGuestBeforeTheirStayEnds() {
        at("2026-09-11T08:00:00Z").given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-14")))
               .event(new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-14"), INSTANT))
               .when()
               .command(new CheckOut(BK_001, ADA))
               .then()
               .success()
               .events(new CheckedOut(BK_001, 101, ADA, date("2026-09-14"), Instant.parse("2026-09-11T08:00:00Z")));
    }

    @Test
    void refusesABookingThatDoesntExist() {
        at(SYNTHETIC_NOW).given()
               .noPriorActivity()
               .when()
               .command(new CheckOut(BK_404, ADA))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void refusesAnEmailThatIsntTheBookings() {
        at(SYNTHETIC_NOW).given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12")))
               .event(new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOut(BK_001, "grace@example.com"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void refusesABookingThatHasntBeenCheckedIn() {
        at(SYNTHETIC_NOW).given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12")))
               .when()
               .command(new CheckOut(BK_001, ADA))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("not-checked-in"));
    }

    @Test
    void refusesABookingAlreadyCheckedOut() {
        at(SYNTHETIC_NOW).given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12")))
               .event(new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-12"), INSTANT))
               .event(new CheckedOut(BK_001, 101, ADA, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOut(BK_001, ADA))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("already-checked-out"));
    }

    // ---------------------------------------------------------------- binding guards

    /** A wrong email must not reveal that the booking was already checked out. */
    @Test
    void aWrongEmailIsNotFoundEvenWhenAlreadyCheckedOut() {
        at(SYNTHETIC_NOW).given()
               .event(booked(BK_001, 101, ADA, date("2026-09-10"), date("2026-09-12")))
               .event(new CheckedIn(BK_001, ADA, NAME, 101, date("2026-09-12"), INSTANT))
               .event(new CheckedOut(BK_001, 101, ADA, date("2026-09-12"), INSTANT))
               .when()
               .command(new CheckOut(BK_001, "grace@example.com"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-not-found"));
    }

    @Test
    void rejectsACheckOutWithNoBookingId() {
        assertThatThrownBy(() -> new CheckOut(null, ADA))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bookingId");
    }

    @Test
    void rejectsACheckOutWithNoEmail() {
        assertThatThrownBy(() -> new CheckOut(BK_001, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    private AxonTestFixture at(String instant) {
        fixture = HotelTestFixture.slice(c -> CheckOutConfiguration.configure(c, now(instant)));
        return fixture;
    }
}
