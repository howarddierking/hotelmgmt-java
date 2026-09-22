package com.hotel.core.viewroomavailability;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomBooked;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The view-room-availability slice, transcribed from the event model.
 *
 * <p>A view slice has no command and no consistency boundary, so there is no {@code AxonTestFixture}
 * here: a projection is a plain object holding a port, and a query handler is a plain object
 * holding the same port. Feed one events, ask the other a question, assert on both the rows and
 * the answer.
 *
 * <p>Eight cases come from the model. Where a model test names only some fields (TR-3) the rest are
 * filled with the obviously-synthetic values below, and no assertion turns on one (TR-4) — note in
 * particular that when a case omits {@code roomType} the same synthetic type is used for both the
 * roll and the search, so nothing is excluded by a value the model never named.
 *
 * <p>The cases after those eight are not in the model. They guard properties this binding must
 * hold whatever the model says: idempotence under replay, and the INV-9 inversion.
 */
class ViewRoomAvailabilityTest {

    /** Filled in where the model's test declarations name no value. Never asserted on. */
    private static final String SYNTHETIC_ROOM_TYPE = "synthetic-room-type";
    private static final Instant SYNTHETIC_ROLLED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant SYNTHETIC_BOOKED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID SYNTHETIC_BOOKING_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String SYNTHETIC_EMAIL = "synthetic@example.invalid";

    private InMemoryRoomAvailabilityRepository repository;
    private RoomAvailabilityProjection projection;
    private RoomAvailabilityQueryHandler queries;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRoomAvailabilityRepository();
        projection = new RoomAvailabilityProjection(repository);
        queries = new RoomAvailabilityQueryHandler(repository);
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void offersARoomWhenEveryRequestedNightIsAvailable() {
        projection.on(new AvailabilityRolled(
                101, "double", 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("double", 2, "2026-09-10", "2026-09-12");

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(repository.find(101, LocalDate.parse("2026-09-11")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    @Test
    void excludesARoomWhenABookingOccupiesOneOfTheRequestedNights() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-11", "2026-09-13");

        assertThat(result.rooms()).isEmpty();
    }

    /** The half-open interval, from the guest's side: the checkout day is somebody else's arrival day. */
    @Test
    void offersARoomFromTheDayAnExistingBookingChecksOut() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-12", "2026-09-14");

        assertThat(repository.find(101, LocalDate.parse("2026-09-12")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(repository.find(101, LocalDate.parse("2026-09-13")).orElseThrow().isAvailable())
                .isTrue();
        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
    }

    @Test
    void offersNothingWhenTheWholeStayRunsPastTheSeededHorizon() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2027-03-01", "2027-03-04");

        assertThat(result.rooms()).isEmpty();
    }

    /** Straddling the horizon edge fails by the same arithmetic as running clean past it — no special case. */
    @Test
    void offersNothingWhenOnlyPartOfTheStayRunsPastTheHorizon() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2027-02-20", "2027-02-24");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void offersNothingForDatesThatHaveAlreadyPassed() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-08-20", "2026-08-22");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void excludesARoomThatCannotSeatTheParty() {
        projection.on(new AvailabilityRolled(
                101, "double", 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("double", 4, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).isEmpty();
    }

    @Test
    void excludesARoomOfADifferentType() {
        projection.on(new AvailabilityRolled(
                101, "double", 2,
                LocalDate.parse("2026-08-25"), LocalDate.parse("2027-02-21"), SYNTHETIC_ROLLED_AT));

        var result = search("suite", 2, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).isEmpty();
    }

    // ------------------------------------------------- properties the binding owns, not the model

    /**
     * INV-9, stated as a test, and the case the model does not have: two rooms, one rolled across
     * the whole stay and one only part of it. The partly-rolled room has no row saying it is taken
     * — it has no row at all — and a query phrased as "nothing says no" would offer it.
     */
    @Test
    void doesNotOfferARoomWhoseRowsCoverOnlyPartOfTheStay() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-14"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                102, SYNTHETIC_ROOM_TYPE, 2,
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
                101, SYNTHETIC_ROOM_TYPE, 2,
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
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT);
        projection.on(rolled);
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT));

        projection.on(rolled);

        assertThat(repository.find(101, LocalDate.parse("2026-09-10")).orElseThrow().isAvailable())
                .isFalse();
        assertThat(search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-10", "2026-09-12").rooms()).isEmpty();
    }

    @Test
    void isIdempotentUnderRedeliveryOfABooking() {
        var booked = new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT);
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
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
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT));

        assertThat(repository.all()).isEmpty();
    }

    /** The trim. Rolling forward drops the nights that have fallen behind the new window. */
    @Test
    void aLaterRollTrimsNightsThatHaveFallenIntoThePast() {
        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));

        projection.on(new AvailabilityRolled(
                101, SYNTHETIC_ROOM_TYPE, 2,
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
                101, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                102, SYNTHETIC_ROOM_TYPE, 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));
        projection.on(new RoomBooked(
                SYNTHETIC_BOOKING_ID, 101, SYNTHETIC_EMAIL,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_BOOKED_AT));

        var result = search(SYNTHETIC_ROOM_TYPE, 2, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(102);
    }

    /**
     * The deliberate extension beyond the model: a blank room type means "any type". The Booking
     * Screen declares {@code roomType}, so the model as written would require it — this behaviour
     * is raised against the model rather than assumed to be there.
     */
    @Test
    void offersEveryTypeWhenNoRoomTypeIsGiven() {
        projection.on(new AvailabilityRolled(
                101, "double", 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));
        projection.on(new AvailabilityRolled(
                102, "suite", 2,
                LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"), SYNTHETIC_ROLLED_AT));

        var result = search(null, 2, "2026-09-10", "2026-09-12");

        assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101, 102);
    }

    // ------------------------------------------------------------------------- query guards

    /**
     * The model's gap, guarded rather than resolved. Stated as a count, a zero-night stay is
     * satisfied by every room in the hotel — including rooms with no rows at all.
     */
    @Test
    void rejectsASearchThatAsksForNoNights() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                SYNTHETIC_ROOM_TYPE, 2, LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-10")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkOut");
    }

    @Test
    void rejectsASearchThatChecksOutBeforeItChecksIn() {
        assertThatThrownBy(() -> new FindAvailableRooms(
                SYNTHETIC_ROOM_TYPE, 2, LocalDate.parse("2026-09-12"), LocalDate.parse("2026-09-10")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkOut");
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

    private FindAvailableRooms.Result search(String roomType, int capacity, String checkIn, String checkOut) {
        return queries.handle(new FindAvailableRooms(
                roomType, capacity, LocalDate.parse(checkIn), LocalDate.parse(checkOut)));
    }
}
