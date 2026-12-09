package com.hotel.core.bookroom;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.services.PaymentGateway;
import com.hotel.core.services.StubPaymentGateway;
import com.hotel.core.shared.DomainRuleViolatedException;
import org.axonframework.common.configuration.Configuration;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.test.fixture.AxonTestFixture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The book-room slice, transcribed from the event model.
 *
 * <p>One case per model test, then the binding's own. Where a model test names only some fields
 * (TR-3) the rest are filled with the synthetic values below (TR-4). The model's
 * {@code clock["Today"]} is the fixture's clock, midday UTC on that date, and its
 * {@code response["Authorize Hold"]} is the stub gateway's reply (TR-6): a test that gives no
 * response fails if the gateway is called.
 *
 * <p>Two model tests, the checkout-day arrival and the other room, expect a booking but give no
 * Authorize Hold response. A booking can't be made without one, so those transcriptions supply a
 * synthetic approval, marked where it is used. That gap is raised against the model.
 */
class BookRoomTest {

    private static final String EMAIL = "guest@example.com";
    private static final BigDecimal RATE_180 = new BigDecimal("180.00");

    /** Filled in where the model's test declarations name no value. */
    private static final String SYNTHETIC_NAME = "Synthetic Guest";
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "synthetic-room-type";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");
    private static final String SYNTHETIC_CARD = "tok-synthetic";
    private static final String SYNTHETIC_AUTHORIZATION = "auth-synthetic";
    private static final LocalDate SYNTHETIC_CHECK_IN = LocalDate.parse("2026-09-01");
    private static final LocalDate SYNTHETIC_CHECK_OUT = LocalDate.parse("2026-09-03");
    private static final Instant SYNTHETIC_BOOKED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID EARLIER_BOOKING = UUID.fromString("00000000-0000-0000-0000-00000000b001");

    /** What the system assigns in these tests, in order. */
    private static final UUID ASSIGNED_BOOKING_ID = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    private static final UUID SECOND_ASSIGNED_ID = UUID.fromString("00000000-0000-0000-0000-00000000b003");

    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private final AtomicReference<Configuration> configuration = new AtomicReference<>();
    private @Nullable AxonTestFixture fixture;
    private Instant now = Instant.EPOCH;

    @AfterEach
    void tearDown() {
        if (fixture != null) {
            fixture.stop();
        }
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void booksARoomAndHolds75PercentOfTheStaysCostOnTheCard() {
        gateway.respondToAuthorizeHold(approved("auth-001"));
        today("2026-08-01").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               .success()
               .events(new RoomBooked(ASSIGNED_BOOKING_ID, 101, EMAIL, date("2026-08-10"), date("2026-08-12"),
                       "tok-visa-4242", RATE_180, new BigDecimal("360.00"), new BigDecimal("270.00"), "auth-001", now));
        assertThat(gateway.authorizeHoldRequests)
                .containsExactly(new PaymentGateway.AuthorizeHold("tok-visa-4242", new BigDecimal("270.00")));
    }

    @Test
    void rejectsBookingWhenAnExistingBookingOverlapsTheDates() {
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(101, "2026-08-12", "2026-08-16"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-unavailable"));
        assertThat(gateway.authorizeHoldRequests).isEmpty();
    }

    @Test
    void allowsBookingWhenTheOverlappingBookingWasAlreadyCheckedOut() {
        gateway.respondToAuthorizeHold(approved("auth-002"));
        today("2026-08-11").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .event(new CheckedOut(EARLIER_BOOKING, 101, EMAIL, date("2026-08-14"),
                       Instant.parse("2026-08-11T09:30:00Z")))
               .when()
               .command(bookRoom(101, "2026-08-12", "2026-08-16"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::bookingId, RoomBooked::roomNumber, RoomBooked::email)
                       .containsExactly(ASSIGNED_BOOKING_ID, 101, EMAIL));
    }

    @Test
    void rejectsABookingWhoseCheckOutIsTheSameDayAsCheckIn() {
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-09-10", "2026-09-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("invalid-stay-dates"));
    }

    @Test
    void rejectsABookingWhoseCheckOutIsBeforeCheckIn() {
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-09-12", "2026-09-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("invalid-stay-dates"));
    }

    @Test
    void rejectsABookingForARoomThatWasNeverAdded() {
        today("2026-08-01").given()
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-found"));
    }

    @Test
    void rejectsABookingForAGuestWhoWasNeverRegistered() {
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("guest-not-registered"));
    }

    @Test
    void allowsABookingThatArrivesOnAnotherBookingsCheckoutDay() {
        gateway.respondToAuthorizeHold(approved(SYNTHETIC_AUTHORIZATION)); // not in the model's test; see class javadoc
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(101, "2026-08-14", "2026-08-16"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::roomNumber, RoomBooked::email, RoomBooked::checkIn, RoomBooked::checkOut)
                       .containsExactly(101, EMAIL, date("2026-08-14"), date("2026-08-16")));
    }

    /** The case that proves the room branch is narrow enough (INV-3). */
    @Test
    void allowsABookingOfAnotherRoomForOverlappingDates() {
        gateway.respondToAuthorizeHold(approved(SYNTHETIC_AUTHORIZATION)); // not in the model's test; see class javadoc
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(roomAdded(102, SYNTHETIC_RATE))
               .event(registered(EMAIL))
               .event(booked(EARLIER_BOOKING, 101, "2026-08-10", "2026-08-14"))
               .when()
               .command(bookRoom(102, "2026-08-12", "2026-08-16"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::roomNumber, RoomBooked::email, RoomBooked::checkIn, RoomBooked::checkOut)
                       .containsExactly(102, EMAIL, date("2026-08-12"), date("2026-08-16")));
    }

    @Test
    void refusesABookingWhenTheCardIsDeclined() {
        gateway.respondToAuthorizeHold(new PaymentGateway.AuthorizeHold.Reply(false, null, "Card declined"));
        today("2026-08-01").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("card-declined"));
        assertThat(gateway.voidHoldRequests).isEmpty();
    }

    @Test
    void roundsTheHoldToTheCent() {
        gateway.respondToAuthorizeHold(approved("auth-003"));
        today("2026-08-01").given()
               .event(roomAdded(101, new BigDecimal("99.99")))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-11"), "tok-visa-4242"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::roomNumber, RoomBooked::totalCost, RoomBooked::holdAmount,
                               RoomBooked::authorizationId)
                       .containsExactly(101, new BigDecimal("99.99"), new BigDecimal("74.99"), "auth-003"));
    }

    @Test
    void refusesAStayThatStartsInThePast() {
        today("2026-08-11").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("stay-in-past"));
    }

    @Test
    void booksAStayThatStartsToday() {
        gateway.respondToAuthorizeHold(approved("auth-004"));
        today("2026-08-10").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::roomNumber, RoomBooked::checkIn, RoomBooked::checkOut,
                               RoomBooked::authorizationId)
                       .containsExactly(101, date("2026-08-10"), date("2026-08-12"), "auth-004"));
    }

    @Test
    void refusesAStayThatEndsMoreThan180DaysOut() {
        today("2026-08-01").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2027-01-27"), date("2027-01-29"), "tok-visa-4242"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("booking-window-exceeded"));
    }

    @Test
    void booksAStayThatEndsExactly180DaysOut() {
        gateway.respondToAuthorizeHold(approved("auth-004"));
        today("2026-08-01").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2027-01-26"), date("2027-01-28"), "tok-visa-4242"))
               .then()
               .success()
               .eventsSatisfy(events -> assertThat(onlyBooking(events))
                       .extracting(RoomBooked::roomNumber, RoomBooked::checkIn, RoomBooked::checkOut,
                               RoomBooked::authorizationId)
                       .containsExactly(101, date("2027-01-26"), date("2027-01-28"), "auth-004"));
    }

    // ---------------------------------------------------------------- binding guards

    /** The email branch must select this guest's registration, not anyone's (INV-3, INV-4). */
    @Test
    void anotherGuestsRegistrationDoesNotCount() {
        today("2026-08-01").given()
               .event(roomAdded(101, SYNTHETIC_RATE))
               .event(registered("someone-else@example.com"))
               .when()
               .command(bookRoom(101, "2026-08-10", "2026-08-12"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("guest-not-registered"));
    }

    /** card-declined is checked last: a booking refused for any other reason never reaches the gateway. */
    @Test
    void aRefusedBookingNeverAsksTheGateway() {
        today("2026-08-11").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("stay-in-past"));
        assertThat(gateway.authorizeHoldRequests).isEmpty();
    }

    /** The checks run in the model's order: an unknown room is reported before bad dates. */
    @Test
    void anUnknownRoomIsReportedBeforeBadDates() {
        today("2026-08-01").given()
               .event(registered(EMAIL))
               .when()
               .command(bookRoom(101, "2026-09-12", "2026-09-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-found"));
    }

    /**
     * INV-11: the room is taken between the hold and saving this booking. While the gateway places
     * the outer booking's hold, another booking of the same room for overlapping dates is made and
     * appended. The outer append's condition then fails, and the outer hold is voided, exactly once.
     * The command is retried, and the retry refuses with room-unavailable without placing a hold.
     */
    @Test
    void voidsTheHoldWhenTheRoomIsTakenBetweenTheHoldAndSaving() {
        gateway.respondToAuthorizeHold(approved("auth-inner"))   // the racing booking's hold, asked first
               .respondToAuthorizeHold(approved("auth-outer"))   // then the outer booking's own
               .respondToVoidHold(new PaymentGateway.VoidHold.Reply(true))
               .duringAuthorizeHold(request -> configuration.get().getComponent(CommandGateway.class)
                       .sendAndWait(new BookRoom(EMAIL, 101, date("2026-08-11"), date("2026-08-13"), "tok-racer")));
        today("2026-08-01").given()
               .event(roomAdded(101, RATE_180))
               .event(registered(EMAIL))
               .when()
               .command(new BookRoom(EMAIL, 101, date("2026-08-10"), date("2026-08-12"), "tok-visa-4242"))
               .then()
               // The append is rejected, the hold voided, and the retry (ConflictRetry) decides again:
               // it sees the racing booking and refuses as the model says. The only Room Booked
               // published is the racer's, appended while the outer hold was being placed.
               .exceptionSatisfies(refusedWith("room-unavailable"));
        assertThat(gateway.voidHoldRequests)
                .containsExactly(new PaymentGateway.VoidHold("auth-outer"));
        assertThat(gateway.authorizeHoldRequests)
                .as("the retry refuses before asking for another hold")
                .hasSize(2);
    }

    // Commands are total (INV-2). roomNumber is a primitive; the other four need a guard.

    @Test
    void rejectsABookingWithNoEmail() {
        assertThatThrownBy(() -> new BookRoom(null, 101, SYNTHETIC_CHECK_IN, SYNTHETIC_CHECK_OUT, SYNTHETIC_CARD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsABookingWithNoCheckIn() {
        assertThatThrownBy(() -> new BookRoom(EMAIL, 101, null, SYNTHETIC_CHECK_OUT, SYNTHETIC_CARD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkIn");
    }

    @Test
    void rejectsABookingWithNoCheckOut() {
        assertThatThrownBy(() -> new BookRoom(EMAIL, 101, SYNTHETIC_CHECK_IN, null, SYNTHETIC_CARD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkOut");
    }

    @Test
    void rejectsABookingWithNoCardToken() {
        assertThatThrownBy(() -> new BookRoom(EMAIL, 101, SYNTHETIC_CHECK_IN, SYNTHETIC_CHECK_OUT, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cardToken");
    }

    // ---------------------------------------------------------------- helpers

    /** The model's {@code clock["Today"]}: the fixture's clock reads midday on that date, in UTC. */
    private AxonTestFixture today(String date) {
        now = LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC);
        Deque<UUID> ids = new ArrayDeque<>(List.of(ASSIGNED_BOOKING_ID, SECOND_ASSIGNED_ID));
        fixture = HotelTestFixture.slice(configurer -> BookRoomConfiguration.configure(
                configurer.componentRegistry(registry -> registry.registerComponent(PaymentGateway.class, c -> {
                    configuration.set(c);
                    return gateway;
                })),
                Clock.fixed(now, ZoneOffset.UTC),
                ids::poll));
        return fixture;
    }

    private static PaymentGateway.AuthorizeHold.Reply approved(String authorizationId) {
        return new PaymentGateway.AuthorizeHold.Reply(true, authorizationId, null);
    }

    private static LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    private static RoomAdded roomAdded(int roomNumber, BigDecimal nightlyRate) {
        return new RoomAdded(roomNumber, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, nightlyRate);
    }

    private static Registered registered(String email) {
        return new Registered(SYNTHETIC_NAME, email);
    }

    private static RoomBooked booked(UUID bookingId, int roomNumber, String checkIn, String checkOut) {
        return new RoomBooked(bookingId, roomNumber, EMAIL, date(checkIn), date(checkOut), SYNTHETIC_CARD,
                SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT);
    }

    private static BookRoom bookRoom(int roomNumber, String checkIn, String checkOut) {
        return new BookRoom(EMAIL, roomNumber, date(checkIn), date(checkOut), SYNTHETIC_CARD);
    }

    private static RoomBooked onlyBooking(List<?> events) {
        assertThat(events).hasSize(1);
        Object event = events.getFirst();
        if (event instanceof org.axonframework.messaging.eventhandling.EventMessage message) {
            event = message.payload();
        }
        assertThat(event).isInstanceOf(RoomBooked.class);
        return (RoomBooked) event;
    }

    private static Consumer<Throwable> refusedWith(String code) {
        return exception -> assertThat(DomainRuleViolatedException.violationOf(exception))
                .isNotNull()
                .extracting(violation -> violation.code())
                .isEqualTo(code);
    }
}
