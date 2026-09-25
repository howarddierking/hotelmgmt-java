package com.hotel.core.bookroom;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.DomainRuleViolatedException;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The book-room slice, transcribed from the event model.
 *
 * <p>The first nine cases are the model's, one per model test. Where a model test names only some
 * fields (TR-3) the rest are filled with the synthetic values below (TR-4). The system assigns
 * {@code bookingId} and {@code bookedAt}, so the fixture fixes where they come from: the model's
 * {@code "bk-001"} is a placeholder, not a UUID, and stands for whatever id the system assigned.
 */
class BookRoomTest {

    private static final String EMAIL = "guest@example.com";

    /** Filled in where the model's test declarations name no value. */
    private static final String SYNTHETIC_NAME = "Synthetic Guest";
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "synthetic-room-type";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final LocalDate SYNTHETIC_CHECK_IN = LocalDate.parse("2026-09-01");
    private static final LocalDate SYNTHETIC_CHECK_OUT = LocalDate.parse("2026-09-03");
    private static final Instant SYNTHETIC_BOOKED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID EARLIER_BOOKING = UUID.fromString("00000000-0000-0000-0000-00000000b001");

    /** What the system assigns in these tests. */
    private static final UUID ASSIGNED_BOOKING_ID = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(configurer -> BookRoomConfiguration.configure(
                configurer, Clock.fixed(NOW, ZoneOffset.UTC), () -> ASSIGNED_BOOKING_ID));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void booksARoomAndEmitsRoomBookedForTheSpecifiedRoom() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, SYNTHETIC_CHECK_IN, SYNTHETIC_CHECK_OUT))
               .then()
               .success()
               .events(new RoomBooked(ASSIGNED_BOOKING_ID, 101, EMAIL, SYNTHETIC_CHECK_IN, SYNTHETIC_CHECK_OUT, NOW));
    }

    @Test
    void rejectsBookingWhenAnExistingBookingOverlapsTheDates() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(101, "2026-08-12", "2026-08-16"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-unavailable"));
    }

    @Test
    void allowsBookingWhenTheOverlappingBookingWasAlreadyCheckedOut() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .event(new CheckedOut(EARLIER_BOOKING, 101, EMAIL, Instant.parse("2026-08-11T09:30:00Z")))
               .when()
               .command(bookRoom(101, "2026-08-12", "2026-08-16"))
               .then()
               .success()
               .events(expectedBooking(101, "2026-08-12", "2026-08-16"));
    }

    @Test
    void rejectsABookingWhoseCheckOutIsTheSameDayAsCheckIn() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-09-10", "2026-09-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("invalid-stay-dates"));
    }

    @Test
    void rejectsABookingWhoseCheckOutIsBeforeCheckIn() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-09-12", "2026-09-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("invalid-stay-dates"));
    }

    @Test
    void rejectsABookingForARoomThatWasNeverAdded() {
        fixture.given()
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-found"));
    }

    @Test
    void rejectsABookingForAGuestWhoWasNeverRegistered() {
        fixture.given()
               .event(roomAdded(101))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("guest-not-registered"));
    }

    @Test
    void allowsABookingThatArrivesOnAnotherBookingsCheckoutDay() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(101, "2026-08-14", "2026-08-16"))
               .then()
               .success()
               .events(expectedBooking(101, "2026-08-14", "2026-08-16"));
    }

    /** The case that proves the room branch is narrow enough (INV-3). */
    @Test
    void allowsABookingOfAnotherRoomForOverlappingDates() {
        fixture.given()
               .event(roomAdded(101))
               .event(roomAdded(102))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(102, "2026-08-12", "2026-08-16"))
               .then()
               .success()
               .events(expectedBooking(102, "2026-08-12", "2026-08-16"));
    }

    // ---------------------------------------------------------------- binding guards

    /** The email branch must select this guest's registration, not anyone's (INV-3, INV-4). */
    @Test
    void anotherGuestsRegistrationDoesNotCount() {
        fixture.given()
               .event(roomAdded(101))
               .event(registered("someone-else@example.com"))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("guest-not-registered"));
    }

    // Commands are total (INV-2). roomNumber is a primitive; the other three need a guard.

    @Test
    void rejectsABookingWithNoEmail() {
        assertThatThrownBy(() -> new BookRoom(null, 101, SYNTHETIC_CHECK_IN, SYNTHETIC_CHECK_OUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsABookingWithNoCheckIn() {
        assertThatThrownBy(() -> new BookRoom(EMAIL, 101, null, SYNTHETIC_CHECK_OUT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkIn");
    }

    @Test
    void rejectsABookingWithNoCheckOut() {
        assertThatThrownBy(() -> new BookRoom(EMAIL, 101, SYNTHETIC_CHECK_IN, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkOut");
    }

    // ---------------------------------------------------------------- helpers

    private static RoomAdded roomAdded(int roomNumber) {
        return new RoomAdded(roomNumber, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY);
    }

    private static Registered registered(String email) {
        return new Registered(SYNTHETIC_NAME, email);
    }

    private static RoomBooked booked(UUID bookingId, int roomNumber, String checkIn, String checkOut) {
        return new RoomBooked(bookingId, roomNumber, EMAIL,
                LocalDate.parse(checkIn), LocalDate.parse(checkOut), SYNTHETIC_BOOKED_AT);
    }

    private static BookRoom bookRoom(int roomNumber, String checkIn, String checkOut) {
        return new BookRoom(EMAIL, roomNumber, LocalDate.parse(checkIn), LocalDate.parse(checkOut));
    }

    private static RoomBooked expectedBooking(int roomNumber, String checkIn, String checkOut) {
        return new RoomBooked(ASSIGNED_BOOKING_ID, roomNumber, EMAIL,
                LocalDate.parse(checkIn), LocalDate.parse(checkOut), NOW);
    }

    private static java.util.function.Consumer<Throwable> refusedWith(String code) {
        return exception -> assertThat(DomainRuleViolatedException.violationOf(exception))
                .isNotNull()
                .extracting(violation -> violation.code())
                .isEqualTo(code);
    }
}
