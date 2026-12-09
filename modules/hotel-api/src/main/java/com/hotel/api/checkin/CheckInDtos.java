package com.hotel.api.checkin;

/**
 * The HTTP wire contract for checking in. The booking id is a string so the edge can tell "absent"
 * and "not a UUID" apart. {@code roomNumber} comes from Booking Lookup; the screen fills it in.
 */
final class CheckInDtos {

    record CheckInRequest(String bookingId, String email, Integer roomNumber) {
    }

    /** What the Check-in Screen shows the guest. */
    record CheckInResponse(String guestName, int roomNumber) {
    }

    private CheckInDtos() {
    }
}
