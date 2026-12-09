package com.hotel.api.booking;

import java.util.UUID;

/**
 * The HTTP wire contract for booking a room, and for looking up a booking's room.
 *
 * <p>{@code roomNumber} is boxed and the dates are strings so the edge can tell "absent" and
 * "unparseable" from a real value, and answer with a 400 that says which — the same reasoning as
 * {@code RoomDtos}. {@code cardToken} is the payment gateway's token for the card; the card details
 * themselves never reach this API.
 */
final class BookingDtos {

    record BookRoomRequest(String email, Integer roomNumber, String checkIn, String checkOut, String cardToken) {
    }

    /** The system-assigned booking id: the one thing about the booking the caller did not send. */
    record BookRoomResponse(UUID bookingId) {
    }

    /** Booking Lookup's answer, which the Check-in Screen fills in the room number from. */
    record BookingRoomResponse(UUID bookingId, int roomNumber) {
    }

    private BookingDtos() {
    }
}
