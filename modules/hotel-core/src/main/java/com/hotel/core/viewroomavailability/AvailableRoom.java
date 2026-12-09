package com.hotel.core.viewroomavailability;

import java.math.BigDecimal;

/**
 * A room offered to the Booking Screen: available for every night of the requested stay.
 *
 * <p>Distinct from {@link RoomAvailability}. That is the read model's row, one per night; this is
 * one per room, and it only exists for a room that already satisfied the whole stay. Collapsing
 * the two would put the caller in a position to re-derive the answer itself, and get it wrong.
 */
public record AvailableRoom(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate) {
}
