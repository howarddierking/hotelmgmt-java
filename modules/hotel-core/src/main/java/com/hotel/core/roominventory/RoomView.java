package com.hotel.core.roominventory;

import com.hotel.core.shared.RoomType;
import com.hotel.core.shared.RoomId;

/**
 * Read model. Shaped for how it is queried, not for how it is written — it is free to
 * denormalise, and it is always rebuildable by replaying the event store.
 */
public record RoomView(
        RoomId roomId,
        String roomNumber,
        RoomType roomType,
        int capacity
) {
}
