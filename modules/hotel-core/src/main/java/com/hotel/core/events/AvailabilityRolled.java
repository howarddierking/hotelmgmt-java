package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A room's availability has been seeded through a given night.
 *
 * <p>This is the fact that puts a room on the booking calendar at all: it declares the window
 * {@code [fromNight, throughNight]} — both ends inclusive — for which the room is offerable, and
 * it is what the {@code view_room_availability} read model turns into one row per night.
 *
 * <p><strong>Nothing writes this event yet.</strong> The {@code roll_availability} slice that
 * emits it is not implemented, so the record exists here for the read side to fold. That is
 * deliberate rather than an omission: the field list is transcribed from the model, which
 * declares it identically in {@code roll-availability.md} and in {@code view-room-availability.md}.
 *
 * <p>{@code roomNumber} is the only tagged component. The model stars it alone, and it is what
 * {@code roll_availability} selects on to find how far it has already rolled (INV-4).
 */
@Event(namespace = AvailabilityRolled.NAMESPACE, name = AvailabilityRolled.NAME)
public record AvailabilityRolled(

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        String roomType,

        int capacity,

        LocalDate fromNight,

        LocalDate throughNight,

        Instant rolledAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "AvailabilityRolled";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
