package com.hotel.core.viewroominventory;

import java.math.BigDecimal;

/** One row of the Room Inventory read model: a room, as Room Added recorded it. */
public record RoomInventoryEntry(int roomNumber, int floor, String roomType, int capacity, BigDecimal nightlyRate) {
}
