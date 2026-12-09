package com.hotel.core.viewroomavailability;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One room, on one night — the read model this slice maintains.
 *
 * <p>The grain is the whole idea. Availability is a property of a room <em>on a night</em>, not of
 * a room, so the key is {@code (roomNumber, night)} and {@code isAvailable} is a fact about that
 * pair. {@code roomType} and {@code capacity} ride along on every row, denormalised, because the
 * query filters on them and a read model is shaped for how it is read. {@code nightlyRate} rides
 * along so the Booking Screen can show the price before the guest books.
 *
 * <p>Rows exist only for nights that have been rolled: from the Monday of the current week through
 * the booking window. A night outside that window has no row at all, which is what makes the window
 * enforceable by the query rather than by a rule somebody has to remember to write (INV-9).
 *
 * <p>{@code night} is the one key no event carries. The projection makes rows by expanding the date
 * ranges on Availability Rolled, Room Booked and Checked Out into one row per night.
 *
 * <p>Derived state, and disposable — drop the table and it is rebuilt by replaying the event store
 * (INV-6).
 */
public record RoomAvailability(
        int roomNumber,
        LocalDate night,
        String roomType,
        int capacity,
        BigDecimal nightlyRate,
        boolean isAvailable
) {
}
