package com.hotel.core.checkin;

import java.util.UUID;

/**
 * Identifies the two facts a check-in is about: this booking, and the guest whose email was given.
 * The model gives Check-in two consistency branches, keyed by each.
 */
record CheckInBoundary(UUID bookingId, String email) {
}
