package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.time.Instant;

/**
 * A room has been cleaned and is ready for its next guest.
 *
 * <p>Written by {@code ready_room}. Folded by {@code view_cleaning_schedule}, and read by
 * {@code check_in} and {@code ready_room} {@code by roomNumber}, which is why that is tagged.
 *
 * <p>Tagging is not retroactive (INV-4), so the starred component is tagged from the first event written.
 */
@Event(namespace = RoomReadied.NAMESPACE, name = RoomReadied.NAME)
public record RoomReadied(

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        String cleanedBy,

        Instant readiedAt
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "RoomReadied";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
