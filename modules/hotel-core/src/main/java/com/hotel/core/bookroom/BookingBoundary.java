package com.hotel.core.bookroom;

/**
 * Identifies the two facts a booking decision is about: this room, and this guest.
 *
 * <p>The model gives {@code Book Room} two consistency branches — the room's history
 * {@code by roomNumber} and the guest's registration {@code by email} — so the boundary is keyed by
 * both. It is still narrow (INV-3): two guests booking different rooms never contend, while two
 * bookings of the same room always do.
 */
record BookingBoundary(int roomNumber, String email) {
}
