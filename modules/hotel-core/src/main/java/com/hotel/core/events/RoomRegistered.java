package com.hotel.core.events;

import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.RoomId;
import com.hotel.core.shared.RoomType;
import org.axonframework.eventsourcing.annotation.EventTag;
import org.axonframework.messaging.core.QualifiedName;
import org.axonframework.messaging.eventhandling.annotation.Event;

/**
 * A room now exists in the hotel's inventory.
 *
 * <p>Events are the one thing slices genuinely share, so they live in their own package rather
 * than inside any single slice. A slice may add events here and subscribe to events another
 * slice wrote; it must never reach into another slice's package for anything else. That single
 * shared dependency is what lets every other part of a slice stay private to it.
 *
 * <p>Both {@code roomId} and {@code roomNumber} are tagged. That is deliberate: it lets one
 * consistency boundary be drawn around "everything about this room" and a different, much
 * narrower one around "everyone claiming this room number".
 *
 * <h2>Why the name is pinned</h2>
 * <p>{@link Event} fixes the name this event is stored under, independently of its Java
 * package and class name. Axon's default resolver derives the stored type from the fully
 * qualified class name, which quietly makes every package a permanent part of the event store's
 * contract: move or rename the class and {@code EventCriteria} stops matching the events already
 * written. That failure is silent — the boundary comes back empty, the decision still runs, and
 * it runs blind, so a uniqueness check simply starts saying yes.
 *
 * <p>Pinning the name is what makes the slice layout free to change. Treat {@link #TYPE} as
 * permanent: changing it is an event-store migration, not a refactor.
 */
@Event(namespace = RoomRegistered.NAMESPACE, name = RoomRegistered.NAME)
public record RoomRegistered(
        @EventTag(key = HotelTags.ROOM_ID)
        RoomId roomId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        String roomNumber,

        RoomType roomType,

        int capacity
) {

    public static final String NAMESPACE = "hotel";
    public static final String NAME = "RoomRegistered";

    /** The stored type. Reference this in {@code EventCriteria}, never {@code class.getName()}. */
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
