package com.hotel.core.shared;

/**
 * The vocabulary of event tags used across the domain.
 *
 * <p>Tags are the mechanism behind Dynamic Consistency Boundaries: every event is written with
 * one or more {@code key -> value} tags, and a command handler declares the consistency boundary
 * it needs by selecting events whose tags match. There are no aggregates and no aggregate
 * identifiers — the boundary is assembled per operation.
 *
 * <p>Keep every tag key in this one place. A typo in a tag key silently produces an empty
 * consistency boundary, which is the most dangerous failure mode in a DCB system: the decision
 * still runs, it just runs blind.
 */
public final class HotelTags {

    /**
     * A guest's email address.
     *
     * <p>This is the hotel's natural identifier for a guest account — it is what the
     * {@code register} slice draws its boundary around to enforce one account per address.
     */
    public static final String EMAIL = "email";

    /**
     * A room's number.
     *
     * <p>The hotel's natural identifier for a physical room — the model gives rooms no surrogate
     * id — and what the {@code addroom} slice draws its boundary around to enforce one room per
     * number.
     */
    public static final String ROOM_NUMBER = "roomNumber";

    /**
     * A booking's identifier.
     *
     * <p>Unlike a guest or a room, a booking has no natural key — the model gives it a surrogate
     * {@code bookingId} — and several slices select on it: {@code check_in} and
     * {@code request_payment} both draw their boundary around one booking. No implemented slice
     * uses it yet; it is declared because {@code RoomBooked} carries the tag from the first event
     * ever written, and tagging is not retroactive (INV-4).
     */
    public static final String BOOKING_ID = "bookingId";

    /**
     * The Monday a booking-window extension is for, as an ISO date.
     *
     * <p>{@code extend_booking_window} draws its boundary around one week, so that a second clock
     * tick in the same week finds the first.
     */
    public static final String WEEK_OF = "weekOf";

        private HotelTags() {
    }
}
