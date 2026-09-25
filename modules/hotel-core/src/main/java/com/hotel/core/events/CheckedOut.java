package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.util.UUID;

/**
 * A guest has left, and their booking no longer holds the room.
 *
 * <p><strong>Nothing writes this event yet</strong> — {@code check_out_automation} is not
 * implemented. The record exists because {@code book_room} reads it: a checked-out booking stops
 * blocking its room. Its field list is transcribed from the model's {@code check-out-automation}
 * slice, which declares it.
 *
 * <p>All three identifying components are tagged, as the model stars them: {@code book_room}
 * selects this event {@code by roomNumber}, while other slices select it by {@code bookingId} and
 * {@code email}. Tagging is not retroactive (INV-4).
 */
@Event(namespace = CheckedOut.NAMESPACE, name = CheckedOut.NAME)
public record CheckedOut(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        @EventTag(key = HotelTags.EMAIL)
        String email,

        Instant checkedOutAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "CheckedOut";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
