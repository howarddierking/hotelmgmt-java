package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;

/**
 * A checked-in guest has been seen outside the hotel's grounds.
 *
 * <p>Written by {@code hotel_proximity_translator}. {@code departedAt} is when the guest was seen,
 * not when the report was processed. Folded by {@code track_guest_presence}, and read {@code by email}
 * by the translator and by {@code check_out_automation}.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = GuestLeftHotel.NAMESPACE, name = GuestLeftHotel.NAME)
public record GuestLeftHotel(

        @EventTag(key = HotelTags.EMAIL)
        String email,

        Instant departedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "GuestLeftHotel";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
