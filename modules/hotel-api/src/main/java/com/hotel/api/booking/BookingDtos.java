package com.hotel.api.booking;

import java.util.UUID;

/**
 * The HTTP wire contract for booking a room.
 *
 * <p>{@code roomNumber} is boxed and the dates are strings so the edge can tell "absent" and
 * "unparseable" from a real value, and answer with a 400 that says which — the same reasoning as
 * {@code RoomDtos}.
 */
final class BookingDtos {

    record BookRoomRequest(String email, Integer roomNumber, String checkIn, String checkOut) {
    }

    /** The system-assigned booking id: the one thing about the booking the caller did not send. */
    record BookRoomResponse(UUID bookingId) {
    }

    private BookingDtos() {
    }
}
