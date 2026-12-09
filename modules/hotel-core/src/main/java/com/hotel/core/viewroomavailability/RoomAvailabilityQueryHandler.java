package com.hotel.core.viewroomavailability;

import com.hotel.core.shared.InvalidStayDates;
import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Answers the Booking Screen, and owns the one rule this slice turns on.
 *
 * <p>The rule, stated the way the model states it:
 *
 * <blockquote>A room qualifies when the count of its available rows in {@code [checkIn, checkOut)}
 * <strong>equals the number of nights requested</strong>, counting only nights on or after
 * today.</blockquote>
 *
 * <p>Written the obvious way instead — "no unavailable row exists for those nights" — a search for
 * dates the projection has no rows for at all would match <em>every</em> room rather than none.
 * That single inversion is INV-9, and it is why the window needs no validation here: rows exist
 * only through the booking window, so a stay beyond it, or straddling its edge, has too few rows to
 * count and matches nothing.
 *
 * <p>Past nights are the one thing the rows can't express. A roll starts on the Monday of the
 * week, so the nights from that Monday to yesterday still have rows, and nothing happens when a
 * day ends to remove them. So the count leaves them out, and a stay that starts in the past falls
 * short the same way. Today is the date of the injected clock, in the hotel's time zone.
 *
 * <p>The counting lives here, in the domain, rather than in a {@code HAVING count(*)} clause in
 * the adapter — so the rule that is easiest to get backwards is the one covered by the slice test
 * that runs in milliseconds. The adapter only narrows rows by night, type and capacity.
 */
record RoomAvailabilityQueryHandler(RoomAvailabilityRepository repository, Clock clock) {

    @QueryHandler
    FindAvailableRooms.Result handle(FindAvailableRooms query) {
        LocalDate today = LocalDate.now(clock);
        // A stay is at least one night. Without this the count below reads 0 == 0 for a
        // zero-night search, and every room in the hotel qualifies.
        if (!query.checkOut().isAfter(query.checkIn())) {
            throw new InvalidStayDates();
        }

        Map<Integer, List<RoomAvailability>> availableNightsByRoom = repository
                .nightsIn(query.checkIn(), query.checkOut(),
                        query.anyRoomType() ? null : query.roomType(), query.capacity())
                .stream()
                .filter(RoomAvailability::isAvailable)
                .filter(night -> !night.night().isBefore(today))
                // TreeMap: rooms come back in room-number order, so the screen is stable between
                // searches whatever order the adapter returned rows in.
                .collect(Collectors.groupingBy(RoomAvailability::roomNumber, TreeMap::new, Collectors.toList()));

        List<AvailableRoom> offered = availableNightsByRoom.values().stream()
                .filter(nights -> nights.size() == query.nightsRequested())
                .map(nights -> {
                    RoomAvailability room = nights.getFirst();
                    return new AvailableRoom(room.roomNumber(), room.roomType(), room.capacity(), room.nightlyRate());
                })
                .toList();

        return new FindAvailableRooms.Result(offered);
    }
}
