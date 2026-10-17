package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.LocalDate;

/**
 * The hotel's booking window now reaches {@code requiredThrough}, for the week starting {@code weekOf}.
 *
 * <p>Written by {@code extend_booking_window}; folded by {@code track_booking_window}. {@code weekOf}
 * is tagged because Extend Booking Window selects past extensions by it.
 */
@Event(namespace = BookingWindowExtended.NAMESPACE, name = BookingWindowExtended.NAME)
public record BookingWindowExtended(

        @EventTag(key = HotelTags.WEEK_OF)
        LocalDate weekOf,

        LocalDate requiredThrough
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "BookingWindowExtended";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
