package com.hotel.core.viewroomavailability;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.InvalidStayDates;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static com.hotel.core.shared.RoomTypes.ANY;

/**
 * The view-room-availability slice, transcribed from the event model.
 *
 * <p>A view slice has no command and no consistency boundary, so there is no {@code AxonTestFixture}
 * here: a projection is a plain object holding a port, and a query handler is a plain object
 * holding the same port. Feed one events, ask the other a question, assert on both the rows and
 * the answer.
 *
 * <p>The first section's cases come from the model, one per model test. Where a model test names
 * only some fields (TR-3) the rest are filled with the obviously-synthetic values below, and no
 * assertion turns on one (TR-4). The model's searches always name a {@code roomType} — a room
 * type, or {@code Any} — so a synthetic type only ever appears on a roll that a search for
 * {@code Any} will match whatever it is.
 *
 * <p>The cases after those are not in the model. They guard properties this binding must hold
 * whatever the model says: idempotence under replay, the INV-9 inversion, and the INV-2 guards.
 */
class ViewRoomAvailabilityTest {

    /** Filled in where the model's test declarations name no value. Never asserted on. */
    private static final String SYNTHETIC_ROOM_TYPE = "synthetic-room-type";
    private static final Instant SYNTHETIC_ROLLED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant SYNTHETIC_BOOKED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID SYNTHETIC_BOOKING_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String SYNTHETIC_EMAIL = "synthetic@example.invalid";
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");
    private static final String SYNTHETIC_CARD = "tok-synthetic";
    private static final String SYNTHETIC_AUTHORIZATION = "auth-synthetic";
    private static final UUID LATER_BOOKING_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final BigDecimal RATE_180 = new BigDecimal("180.00");

    /** The model's {@code clock["Today"]} for most of its cases. */
    private static final String MODEL_TODAY = "2026-08-25";

    private InMemoryRoomAvailabilityRepository repository;
    private RoomAvailabilityProjection projection;
    private RoomAvailabilityQueryHandler queries;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRoomAvailabilityRepository();
        projection = new RoomAvailabilityProjection(repository, ZoneOffset.UTC);
        today(MODEL_TODAY);
    }

    /** The model's {@code clock["Today"]}: the query's clock reads midday on that date, in UTC. */
    private void today(String date) {
        queries = new RoomAvailabilityQueryHandler(repository,
                Clock.fixed(LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void offersARoomWhenEveryRequestedNightIsAvailable() {
        projection.on(new AvailabilityRolled(
                101, "double", 2, RATE_180,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("double", 2, "2026-09-10", "2026-09-12");

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow())
                .extracting(RoomAvailability::nightlyRate, RoomAvailability::isAvailable)
                .containsExactly(RATE_180, true);
        assertThat(repository.find(101, LocalDate.parse("2026-09-11")).orElseThrow())
                .extracting(RoomAvailability::nightlyRate, RoomAvailability::isAvailable)
                .containsExactly(RATE_180, true);
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber, AvailableRoom::nightlyRate)
                .containsExactly(tuple(101, RATE_180));
    }

    @Test
    void excludesARoomWhenABookingOccupiesOneOfTheRequestedNights() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT));

        var result = search(ANY, 2, "2026-09-11", "2026-09-13");

        assertThat(result.rooms()).isEmpty();
    }

    /** The half-open interval, from the guest's side: the checkout day is somebody else's arrival day. */
    @Test
    void offersARoomFromTheDayAnExistingBookingChecksOut() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT));

        var result = search(ANY, 2, "2026-09-12", "2026-09-14");

        assertThat(repository.find(101, LocalDate.parse("2026-09-12")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(repository.find(101, LocalDate.parse("2026-09-13")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    @Test
    void offersNothingWhenTheWholeStayRunsPastTheSeededHorizon() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2027-03-01", "2027-03-04");

        assertThat(result.rooms()).isEmpty();
    }

    /** Straddling the horizon edge fails by the same arithmetic as running clean past it — no special case. */
    @Test
    void offersNothingWhenOnlyPartOfTheStayRunsPastTheHorizon() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2027-02-20", "2027-02-24");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void offersNothingForDatesThatHaveAlreadyPassed() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2026-08-20", "2026-08-22");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void excludesARoomThatCannotSeatTheParty() {
        projection.on(new AvailabilityRolled(
                101, "double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 4, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void excludesARoomOfADifferentType() {
        projection.on(new AvailabilityRolled(
                101, "double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("suite", 2, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void refusesASearchWhoseCheckOutIsTheSameDayAsCheckIn() {
        projection.on(new AvailabilityRolled(
                101, "double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        assertThatThrownBy(() -> search(ANY, 2, "2026-09-10", "2026-09-10"))
                .isInstanceOf(InvalidStayDates.class)
                .satisfies(refused -> assertThat(DomainRuleViolatedException.violationOf(refused).code())
                        .isEqualTo("invalid-stay-dates"));
    }

    @Test
    void refusesASearchWhoseCheckOutIsBeforeCheckIn() {
        projection.on(new AvailabilityRolled(
                101, "double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        assertThatThrownBy(() -> search(ANY, 2, "2026-09-12", "2026-09-10"))
                .isInstanceOf(InvalidStayDates.class)
                .satisfies(refused -> assertThat(DomainRuleViolatedException.violationOf(refused).code())
                        .isEqualTo("invalid-stay-dates"));
    }

    @Test
    void offersRoomsOfEveryTypeWhenTheSearchAsksForAny() {
        projection.on(new AvailabilityRolled(
                101, "Double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                201, "Suite", 4, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2026-09-10", "2026-09-11");

        assertThat(result.rooms())
                .extracting(AvailableRoom::roomNumber, AvailableRoom::roomType)
                .containsExactly(tuple(101, "Double"), tuple(201, "Suite"));
    }

    @Test
    void offersOnlyRoomsOfTheNamedTypeWhenTheSearchNamesOne() {
        projection.on(new AvailabilityRolled(
                101, "Double", 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                201, "Suite", 4, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("Suite", 2, "2026-09-10", "2026-09-11");

        assertThat(result.rooms())
                .extracting(AvailableRoom::roomNumber, AvailableRoom::roomType)
                .containsExactly(tuple(201, "Suite"));
    }

    /**
     * The model names this {@code room-type-required}. Under INV-2 a missing field is a programming
     * error rather than a refusal, so it cannot be built at all; the HTTP edge reports it as a 400
     * carrying the model's code.
     */
    @Test
    void refusesASearchWithNoRoomType() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                null, 2, LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roomType");
    }

    @Test
    void offersARoomForAStayWhoseLastNightIsTheRolledThroughNight() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2027-02-20", "2027-02-22");

        assertThat(repository.find(101, LocalDate.parse("2027-02-20")).orElseThrow().isAvailable()).isTrue();
        assertThat(repository.find(101, LocalDate.parse("2027-02-21")).orElseThrow().isAvailable()).isTrue();
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    @Test
    void offersNothingForNightsALaterRollMovedTheCalendarPast() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-01"), LocalDate.parse("2027-02-28"), SYNTHETIC_ROLLED_AT));

        var result = search(ANY, 2, "2026-08-26", "2026-08-28");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void offersTheNightsAnEarlyCheckoutGaveBack() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(booked(SYNTHETIC_BOOKING_ID, "2026-09-10", "2026-09-14"));
        projection.on(checkedOut(SYNTHETIC_BOOKING_ID, "2026-09-14", "2026-09-11T08:00:00Z"));
        today("2026-09-11");

        var result = search(ANY, 2, "2026-09-11", "2026-09-14");

        for (String night : new String[] {"2026-09-11", "2026-09-12", "2026-09-13"}) {
            assertThat(repository.find(101, LocalDate.parse(night)).orElseThrow().isAvailable()).isTrue();
        }
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    @Test
    void offersNothingForNightsEarlierThisWeekThatHavePassed() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-07"), LocalDate.parse("2027-03-06"), SYNTHETIC_ROLLED_AT));
        today("2026-09-09");

        var result = search(ANY, 2, "2026-09-08", "2026-09-10");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void offersAStayStartingToday() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-07"), LocalDate.parse("2027-03-06"), SYNTHETIC_ROLLED_AT));
        today("2026-09-09");

        var result = search(ANY, 2, "2026-09-09", "2026-09-10");

        assertThat(repository.find(101, LocalDate.parse("2026-09-09")).orElseThrow().isAvailable()).isTrue();
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    // ------------------------------------------------- properties the binding owns, not the model

    /** The nights already stayed stay occupied: a checkout frees only from its own day on. */
    @Test
    void anEarlyCheckoutDoesNotFreeTheNightsAlreadyStayed() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(booked(SYNTHETIC_BOOKING_ID, "2026-09-10", "2026-09-14"));

        projection.on(checkedOut(SYNTHETIC_BOOKING_ID, "2026-09-14", "2026-09-11T08:00:00Z"));

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable()).isFalse();
        assertThat(repository.find(101, LocalDate.parse("2026-09-11")).orElseThrow().isAvailable()).isTrue();
    }

    /** A checkout on or after the booking's checkOut date frees nothing. */
    @Test
    void aCheckoutOnTheLastDayFreesNothing() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(booked(SYNTHETIC_BOOKING_ID, "2026-09-10", "2026-09-12"));

        projection.on(checkedOut(SYNTHETIC_BOOKING_ID, "2026-09-12", "2026-09-12T09:00:00Z"));

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable()).isFalse();
        assertThat(repository.find(101, LocalDate.parse("2026-09-11")).orElseThrow().isAvailable()).isFalse();
    }

    /**
     * Why a freed night remembers who held it. A night an early checkout gave back is booked by
     * someone else, and then the checkout is redelivered: it must not hand that night out again.
     */
    @Test
    void aRedeliveredCheckoutDoesNotFreeANightALaterBookingTook() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(booked(SYNTHETIC_BOOKING_ID, "2026-09-10", "2026-09-14"));
        var checkout = checkedOut(SYNTHETIC_BOOKING_ID, "2026-09-14", "2026-09-11T08:00:00Z");
        projection.on(checkout);
        projection.on(booked(LATER_BOOKING_ID, "2026-09-12", "2026-09-14"));

        projection.on(checkout);

        assertThat(repository.find(101, LocalDate.parse("2026-09-11")).orElseThrow().isAvailable()).isTrue();
        assertThat(repository.find(101, LocalDate.parse("2026-09-12")).orElseThrow().isAvailable()).isFalse();
        assertThat(repository.find(101, LocalDate.parse("2026-09-13")).orElseThrow().isAvailable()).isFalse();
    }

    /** The day of a checkout is the hotel's date: 03:00 UTC on the 11th is still the 10th in Chicago. */
    @Test
    void theDayOfACheckoutIsReadInTheHotelsTimeZone() {
        projection = new RoomAvailabilityProjection(repository, java.time.ZoneId.of("America/Chicago"));
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(booked(SYNTHETIC_BOOKING_ID, "2026-09-10", "2026-09-14"));

        projection.on(checkedOut(SYNTHETIC_BOOKING_ID, "2026-09-14", "2026-09-11T03:00:00Z"));

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable()).isTrue();
    }

    /**
     * INV-9, stated as a test, and the case the model does not have: two rooms, one rolled across
     * the whole stay and one only part of it. The partly-rolled room has no row saying it is taken
     * — it has no row at all — and a query phrased as "nothing says no" would offer it.
     */
    @Test
    void doesNotOfferARoomWhoseRowsCoverOnlyPartOfTheStay() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-14"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                102, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-11"), SYNTHETIC_ROLLED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-10", "2026-09-14");

        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    /**
     * At-least-once delivery and replays both re-apply events, so applying one twice must be
     * indistinguishable from applying it once.
     */
    @Test
    void isIdempotentUnderRedeliveryOfARoll() {
        var rolled = new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT);

        projection.on(rolled);
        projection.on(rolled);

        assertThat(repository.all()).hasSize(3);
    }

    /**
     * The reason the seed is insert-if-absent rather than an upsert. A roll redelivered after a
     * booking must not hand the night back out — nothing throws if it does, the room simply
     * becomes bookable twice.
     */
    @Test
    void aRedeliveredRollDoesNotReleaseANightABookingHasTaken() {
        var rolled = new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT);
        projection.on(rolled);
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT));

        projection.on(rolled);

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable())
                .isFalse();
        assertThat(search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-10", "2026-09-12").rooms()).isEmpty();
    }

    @Test
    void isIdempotentUnderRedeliveryOfABooking() {
        var booked = new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT);
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));

        projection.on(booked);
        projection.on(booked);

        assertThat(repository.all())
                .extracting(RoomAvailability::night, RoomAvailability::isAvailable)
                .containsExactly(
                        tuple(LocalDate.parse("2026-09-10"), false),
                        tuple(LocalDate.parse("2026-09-11"), false),
                        tuple(LocalDate.parse("2026-09-12"), true));
    }

    /** A booking whose nights were never rolled records nothing — there is no complete row to write. */
    @Test
    void aBookingOutsideTheSeededWindowLeavesTheReadModelAlone() {
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT));

        assertThat(repository.all()).isEmpty();
    }

    /** The trim. Rolling forward drops the nights that have fallen behind the new window. */
    @Test
    void aLaterRollTrimsNightsThatHaveFallenIntoThePast() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));

        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-12"), LocalDate.parse("2026-09-14"), SYNTHETIC_ROLLED_AT));

        assertThat(repository.all())
                .extracting(RoomAvailability::night)
                .containsExactly(
                        LocalDate.parse("2026-09-12"),
                        LocalDate.parse("2026-09-13"),
                        LocalDate.parse("2026-09-14"));
    }

    /** One booked room must not take the others down with it. */
    @Test
    void stillOffersTheOtherRoomsWhenOneIsBooked() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                102, SYNTHETIC_ROOM_TYPE, 2, SYNTHETIC_RATE,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(102);
    }

    // ------------------------------------------------------------------------- query guards

    @Test
    void rejectsASearchWithABlankRoomType() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                "  ", 2, LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roomType");
    }

    @Test
    void rejectsASearchWithNoCheckInDate() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                SYNTHETIC_ROOM_TYPE, 2, null, LocalDate.parse("2026-09-12")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkIn");
    }

    @Test
    void rejectsASearchWithNoCheckOutDate() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                SYNTHETIC_ROOM_TYPE, 2, LocalDate.parse("2026-09-10"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkOut");
    }

    @Test
    void rejectsASearchForNoGuests() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                SYNTHETIC_ROOM_TYPE, 0, LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("capacity");
    }

    private static RoomBooked booked(UUID bookingId, String checkIn, String checkOut) {
        return new RoomBooked(bookingId, 101, SYNTHETIC_EMAIL, LocalDate.parse(checkIn), LocalDate.parse(checkOut),
                SYNTHETIC_CARD, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_AUTHORIZATION, SYNTHETIC_BOOKED_AT);
    }

    private static CheckedOut checkedOut(UUID bookingId, String checkOut, String checkedOutAt) {
        return new CheckedOut(bookingId, 101, SYNTHETIC_EMAIL, LocalDate.parse(checkOut), Instant.parse(checkedOutAt));
    }

    private FindAvailableRooms.Result search(String roomType, int capacity, String checkIn, String checkOut) {
        return queries.handle(new FindAvailableRooms(
                roomType, capacity, LocalDate.parse(checkIn), LocalDate.parse(checkOut)));
    }
}
