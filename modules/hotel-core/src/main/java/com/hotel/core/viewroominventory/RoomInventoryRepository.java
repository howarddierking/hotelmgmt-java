package com.hotel.core.viewroominventory;

import java.util.List;

/**
 * Port. The domain states what it needs from storage; the Postgres adapter in
 * {@code hotel-persistence} provides it, and tests bind an in-memory one.
 *
 * <p>Writes are idempotent by contract: a streaming processor delivers at least once and a replay
 * re-applies the whole history, so adding a room twice must leave one row.
 */
public interface RoomInventoryRepository {

    /** Adds the room's row unless it already has one. */
    void add(RoomInventoryEntry room);

    /** Every room, in room-number order. */
    List<RoomInventoryEntry> all();
}
