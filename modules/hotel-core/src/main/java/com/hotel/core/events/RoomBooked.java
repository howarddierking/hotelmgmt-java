package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A guest holds a room for a stay of {@code [checkIn, checkOut)}.
 *
 * <p>The interval is half-open, and that is the whole of the hotel's occupancy arithmetic: a
 * booking of the 10th to the 12th occupies the nights of the 10th and the 11th, and the room is
 * free again on the 12th for someone else to arrive.
 *
 * <p><strong>Nothing writes this event yet</strong> — {@code book_room} is not implemented. The
 * record exists because {@code view_room_availability} folds it; its field list is transcribed
 * from the model, which declares it identically in {@code book-room.md} and in
 * {@code view-room-availability.md}.
 *
 * <p>Both starred components are tagged, and the model says why each is needed: {@code book_room}
 * selects prior bookings {@code by roomNumber}, while {@code check_in} and {@code request_payment}
 * select this same event {@code by bookingId}. Tagging is not retroactive (INV-4), so a component
 * a future decision selects on has to be tagged the day the event is first written.
 */
@Event(namespace = RoomBooked.NAMESPACE, name = RoomBooked.NAME)
public record RoomBooked(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        String email,

        LocalDate checkIn,

        LocalDate checkOut,

        Instant bookedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "RoomBooked";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
