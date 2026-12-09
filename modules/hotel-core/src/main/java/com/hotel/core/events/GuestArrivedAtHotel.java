package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;

/**
 * A guest who had left has been seen inside the hotel's grounds again.
 *
 * <p>Written by {@code hotel_proximity_translator}. {@code arrivedAt} is when the guest was seen.
 * Folded by {@code track_guest_presence}, and read {@code by email} by the translator and by
 * {@code check_out_automation}.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = GuestArrivedAtHotel.NAMESPACE, name = GuestArrivedAtHotel.NAME)
public record GuestArrivedAtHotel(

        @EventTag(key = HotelTags.EMAIL)
        String email,

        Instant arrivedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "GuestArrivedAtHotel";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
