package com.hotel.core.room.write.registerroom;

import com.hotel.core.room.RoomType;
import com.hotel.core.shared.ids.RoomId;
import org.axonframework.modelling.annotation.TargetEntityId;

/**
 * Add a room to the hotel's inventory.
 *
 * <p>{@link TargetEntityId} tells Axon which consistency boundary to source before the
 * handler runs. It is derived rather than carried as a field, because the caller thinks in
 * terms of "a room with number 101", not in terms of the boundary the decision needs.
 */
public record RegisterRoom(
        RoomId roomId,
        String roomNumber,
        RoomType roomType,
        int capacity
) {

    @TargetEntityId
    private RoomNumber targetRoomNumber() {
        return new RoomNumber(roomNumber);
    }
}
