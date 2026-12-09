package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A guest has left, and their booking no longer holds the room.
 *
 * <p>Written by two slices: {@code check_out}, when the guest checks out themselves, and
 * {@code check_out_automation}, for a guest who left after their stay ended. It carries the
 * booking's {@code checkOut} date so that an early checkout can give back the nights the guest no
 * longer needs.
 *
 * <p>All three identifying components are tagged, as the model stars them: {@code book_room},
 * {@code check_in} and {@code ready_room} select this event {@code by roomNumber}; {@code check_out}
 * and {@code settle_folio} by {@code bookingId}; {@code hotel_proximity_translator} by {@code email}.
 * Tagging is not retroactive (INV-4).
 */
@Event(namespace = CheckedOut.NAMESPACE, name = CheckedOut.NAME)
public record CheckedOut(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        @EventTag(key = HotelTags.EMAIL)
        String email,

        LocalDate checkOut,

        Instant checkedOutAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "CheckedOut";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
