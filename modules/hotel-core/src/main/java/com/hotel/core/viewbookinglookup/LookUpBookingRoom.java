package com.hotel.core.viewbookinglookup;

import com.hotel.core.shared.Require;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * The Check-in Screen's question: which room is this booking for? The screen fills in the
 * {@code roomNumber} that Check-in needs from the answer. It is only a lookup: Check-in itself
 * confirms the room against the booking.
 */
public record LookUpBookingRoom(UUID bookingId) {

    public LookUpBookingRoom {
        bookingId = Require.present(bookingId, "bookingId");
    }

    /** {@code roomNumber} is null for a booking the lookup doesn't know, which the screen says plainly. */
    public record Result(@Nullable Integer roomNumber) {
    }
}
