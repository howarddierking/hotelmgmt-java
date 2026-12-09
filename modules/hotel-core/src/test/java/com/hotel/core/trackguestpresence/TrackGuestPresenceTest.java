package com.hotel.core.trackguestpresence;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.NAME;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.Synthetic.instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The track-guest-presence slice, transcribed from the event model. The model's times are UTC, so
 * the projection runs with the hotel in UTC; one binding case moves it to show the zone is used.
 */
class TrackGuestPresenceTest {

    private static final String ADA = "ada@example.com";

    private final InMemoryGuestRosterRepository repository = new InMemoryGuestRosterRepository();
    private GuestRosterProjection projection = new GuestRosterProjection(repository, ZoneOffset.UTC);

    @Test
    void listsAGuestWhenTheyCheckIn() {
        projection.on(new CheckedIn(BK_001, ADA, "Ada Lovelace", 101, date("2026-09-12"),
                instant("2026-09-10T15:00:00Z")));

        assertThat(repository.all()).containsExactly(new GuestRosterEntry(BK_001, ADA, "Ada Lovelace", 101,
                instant("2026-09-10T15:00:00Z"), instant("2026-09-12T10:00:00Z"), true));
    }

    @Test
    void marksAGuestAwayWhenTheyLeave() {
        projection.on(checkedIn(BK_001, 101));
        projection.on(new GuestLeftHotel(ADA, INSTANT));

        assertThat(roster()).containsExactly(tuple(BK_001, ADA, 101, instant("2026-09-12T10:00:00Z"), false));
    }

    @Test
    void marksAGuestBackWhenTheyReturn() {
        projection.on(checkedIn(BK_001, 101));
        projection.on(new GuestLeftHotel(ADA, INSTANT));
        projection.on(new GuestArrivedAtHotel(ADA, INSTANT));

        assertThat(roster()).containsExactly(tuple(BK_001, ADA, 101, instant("2026-09-12T10:00:00Z"), true));
    }

    @Test
    void removesABookingOnceItIsCheckedOut() {
        projection.on(checkedIn(BK_001, 101));
        projection.on(new CheckedOut(BK_001, ROOM, ADA, date("2026-09-12"), INSTANT));

        assertThat(repository.all()).isEmpty();
    }

    @Test
    void aGuestsDepartureAppliesToEachOfTheirBookings() {
        projection.on(checkedIn(BK_001, 101));
        projection.on(checkedIn(BK_002, 102));
        projection.on(new GuestLeftHotel(ADA, INSTANT));

        assertThat(roster()).containsExactly(
                tuple(BK_001, ADA, 101, instant("2026-09-12T10:00:00Z"), false),
                tuple(BK_002, ADA, 102, instant("2026-09-12T10:00:00Z"), false));
    }

    // ---------------------------------------------------------------- binding guards

    /** Checkout time is 10:00 on the hotel's clock, not UTC's. */
    @Test
    void checkOutByIsTenOClockInTheHotelsTimeZone() {
        projection = new GuestRosterProjection(repository, ZoneId.of("America/Chicago"));
        projection.on(checkedIn(BK_001, 101));

        assertThat(repository.all()).extracting(GuestRosterEntry::checkOutBy)
                .containsExactly(instant("2026-09-12T15:00:00Z"));
    }

    /** Another guest leaving doesn't mark this one away. */
    @Test
    void anotherGuestsDepartureLeavesThisGuestPresent() {
        projection.on(checkedIn(BK_001, 101));
        projection.on(new GuestLeftHotel("grace@example.com", INSTANT));

        assertThat(repository.all()).extracting(GuestRosterEntry::isPresent).containsExactly(true);
    }

    /** A redelivered check-in must not undo a departure recorded since. */
    @Test
    void aRedeliveredCheckInDoesNotMarkAnAbsentGuestPresent() {
        var checkIn = checkedIn(BK_001, 101);
        projection.on(checkIn);
        projection.on(new GuestLeftHotel(ADA, INSTANT));
        projection.on(checkIn);

        assertThat(repository.all()).extracting(GuestRosterEntry::isPresent).containsExactly(false);
    }

    private java.util.List<org.assertj.core.groups.Tuple> roster() {
        return repository.all().stream()
                         .map(row -> tuple(row.bookingId(), row.email(), row.roomNumber(), row.checkOutBy(),
                                 row.isPresent()))
                         .toList();
    }

    private static CheckedIn checkedIn(UUID bookingId, int roomNumber) {
        return new CheckedIn(bookingId, ADA, NAME, roomNumber, date("2026-09-12"), INSTANT);
    }
}
