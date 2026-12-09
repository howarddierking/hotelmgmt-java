package com.hotel.core.viewbookinglookup;

import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The port, held in a map: what a test needs, and the contract the Postgres adapter must keep. */
final class InMemoryBookingLookupRepository implements BookingLookupRepository {

    private final Map<UUID, Integer> rooms = new ConcurrentHashMap<>();

    @Override
    public void add(UUID bookingId, int roomNumber) {
        rooms.putIfAbsent(bookingId, roomNumber);
    }

    @Override
    public OptionalInt roomOf(UUID bookingId) {
        Integer room = rooms.get(bookingId);
        return room == null ? OptionalInt.empty() : OptionalInt.of(room);
    }
}
