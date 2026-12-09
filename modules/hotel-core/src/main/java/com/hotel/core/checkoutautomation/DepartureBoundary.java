package com.hotel.core.checkoutautomation;

import java.util.UUID;

/** The two facts the decision is about: this booking, and where its guest is. */
record DepartureBoundary(UUID bookingId, String email) {
}
