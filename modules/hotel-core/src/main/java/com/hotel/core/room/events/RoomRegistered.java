package com.hotel.core.room.events;

import com.hotel.core.room.RoomType;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.ids.RoomId;
import org.axonframework.eventsourcing.annotation.EventTag;

/**
 * A room now exists in the hotel's inventory.
 *
 * <p>Events live in the capability package, not inside a slice, because they are the
 * contract <em>between</em> slices. A slice may only ever add events to this package;
 * it must never reach into another slice's internals.
 *
 * <p>Both {@code roomId} and {@code roomNumber} are tagged. That is deliberate: it lets one
 * consistency boundary be drawn around "everything about this room" and a different,
 * much narrower one around "everyone claiming this room number".
 */
public record RoomRegistered(
        @EventTag(key = HotelTags.ROOM_ID)
        RoomId roomId,

        @EventTag(key = HotelTags.ROOM_NUMBER)
        String roomNumber,

        RoomType roomType,

        int capacity
) {
}
