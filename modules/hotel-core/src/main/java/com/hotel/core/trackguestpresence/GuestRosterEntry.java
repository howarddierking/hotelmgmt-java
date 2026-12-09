package com.hotel.core.trackguestpresence;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of the Guest Roster: a checked-in booking, and whether its guest is at the hotel.
 *
 * @param checkOutBy when the guest is expected to have checked out: 10:00 on the booking's
 *                   {@code checkOut} date, in the hotel's time zone
 */
public record GuestRosterEntry(
        UUID bookingId,
        String email,
        String guestName,
        int roomNumber,
        Instant checkedInAt,
        Instant checkOutBy,
        boolean isPresent
) {
}
