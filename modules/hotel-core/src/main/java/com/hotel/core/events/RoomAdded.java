package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

import java.math.BigDecimal;

/**
 * A physical room now exists in the hotel's inventory.
 *
 * <p>{@code roomNumber} is tagged and the rest are not, because the room number is what
 * identifies the room and what any boundary needs to select on — it is the room's identity, and
 * the model gives it no surrogate id. Floor, type, capacity and nightly rate are carried but not selectable;
 * see INV-4 in {@code docs/logical-spec.md} for why that distinction is not free to get wrong.
 *
 * <p>{@link Event} pins the stored name per INV-1. Treat {@link #TYPE} as permanent: changing it
 * is an event-store migration, not a refactor.
 */
@Event(namespace = RoomAdded.NAMESPACE, name = RoomAdded.NAME)
public record RoomAdded(

        @EventTag(key = HotelTags.ROOM_NUMBER)
        int roomNumber,

        int floor,

        String roomType,

        int capacity,

        // The price of one night in the room. Book Room prices a stay from it.
        BigDecimal nightlyRate
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "RoomAdded";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
