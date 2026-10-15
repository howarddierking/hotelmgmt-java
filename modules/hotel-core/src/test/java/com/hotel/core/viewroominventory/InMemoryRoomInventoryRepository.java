package com.hotel.core.viewroominventory;

import java.util.List;
import java.util.TreeMap;

/** Test double for the port. A TreeMap keyed by room number gives the adapter's ordering for free. */
class InMemoryRoomInventoryRepository implements RoomInventoryRepository {

    private final TreeMap<Integer, RoomInventoryEntry> rooms = new TreeMap<>();

    @Override
    public void add(RoomInventoryEntry room) {
        rooms.putIfAbsent(room.roomNumber(), room);
    }

    @Override
    public List<RoomInventoryEntry> all() {
        return List.copyOf(rooms.values());
    }
}
