package com.hotel.core.trackavailabilityhorizon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;

/** Test double for the port, honouring the same contract as the adapter. */
public class InMemoryAvailabilityHorizonRepository implements AvailabilityHorizonRepository {

    private final TreeMap<Integer, AvailabilityHorizonEntry> rooms = new TreeMap<>();

    @Override
    public void addRoom(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate) {
        rooms.putIfAbsent(roomNumber, new AvailabilityHorizonEntry(roomNumber, roomType, capacity, nightlyRate, null));
    }

    @Override
    public void recordSeededThrough(int roomNumber, LocalDate throughNight) {
        rooms.computeIfPresent(roomNumber, (number, room) ->
                room.seededThrough() != null && !throughNight.isAfter(room.seededThrough())
                        ? room
                        : new AvailabilityHorizonEntry(number, room.roomType(), room.capacity(), room.nightlyRate(), throughNight));
    }

    @Override
    public List<AvailabilityHorizonEntry> all() {
        return List.copyOf(rooms.values());
    }
}
