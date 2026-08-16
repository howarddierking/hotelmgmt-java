package com.hotel.core.room.read.rooms;

import com.hotel.core.shared.ids.RoomId;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Test double for the read-model port. Its existence is the payoff of declaring the port in
 * the domain: projections can be tested without Postgres, Docker or Flyway.
 */
class InMemoryRoomViewRepository implements RoomViewRepository {

    private final ConcurrentHashMap<RoomId, RoomView> rooms = new ConcurrentHashMap<>();

    @Override
    public void save(RoomView room) {
        rooms.put(room.roomId(), room);
    }

    @Override
    public Optional<RoomView> findById(RoomId roomId) {
        return Optional.ofNullable(rooms.get(roomId));
    }

    @Override
    public List<RoomView> findAll() {
        var all = new ArrayList<>(rooms.values());
        all.sort(Comparator.comparing(RoomView::roomNumber));
        return List.copyOf(all);
    }
}
