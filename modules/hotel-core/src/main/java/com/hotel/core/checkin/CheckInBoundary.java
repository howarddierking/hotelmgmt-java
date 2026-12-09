package com.hotel.core.checkin;

import java.util.UUID;

/**
 * Identifies the three facts a check-in is about: this booking, the guest whose email was given,
 * and the room. The model gives Check-in three consistency branches, keyed by each.
 */
record CheckInBoundary(UUID bookingId, String email, int roomNumber) {
}
