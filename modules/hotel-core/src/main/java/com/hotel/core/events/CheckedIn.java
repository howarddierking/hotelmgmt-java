package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.util.UUID;

/**
 * A guest has arrived and checked in for their booking.
 *
 * <p>Written by {@code check_in}. Both starred components are tagged: {@code check_in} and
 * {@code check_out_automation} select this event by {@code bookingId}, and
 * {@code hotel_proximity_translator} selects it by {@code email}. Tagging is not retroactive (INV-4).
 */
@Event(namespace = CheckedIn.NAMESPACE, name = CheckedIn.NAME)
public record CheckedIn(

        @EventTag(key = HotelTags.BOOKING_ID)
        UUID bookingId,

        @EventTag(key = HotelTags.EMAIL)
        String email,

        String guestName,

        int roomNumber,

        Instant checkedInAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "CheckedIn";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
