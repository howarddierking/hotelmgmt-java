package com.hotel.core.viewroominventory;

import java.util.List;

/**
 * The Room Management screen's question: which rooms does the hotel have?
 *
 * <p>It takes no criteria, because the screen shows the whole inventory.
 */
public record ListRoomInventory() {

    /** Every room, in room-number order. Empty when no rooms have been added. */
    public record Result(List<RoomInventoryEntry> rooms) {
    }
}
