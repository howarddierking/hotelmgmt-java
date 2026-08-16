package com.hotel.core.room.read.rooms;

import com.hotel.core.shared.ids.RoomId;

import java.util.List;
import java.util.Optional;

/**
 * Port. The domain states what it needs from storage; it does not state how.
 *
 * <p>The JDBC/Postgres adapter lives in {@code hotel-persistence} and is bound to this
 * interface by the composition root. Tests bind an in-memory adapter instead, which is why
 * slice tests need no database.
 */
public interface RoomViewRepository {

    void save(RoomView room);

    Optional<RoomView> findById(RoomId roomId);

    List<RoomView> findAll();
}
