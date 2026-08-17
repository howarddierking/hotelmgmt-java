package com.hotel.core.roominventory;

import com.hotel.core.shared.RoomId;
import org.jspecify.annotations.Nullable;

public record FindRoomById(RoomId roomId) {

    /** {@code room} is {@code null} when no room with that id has been projected yet. */
    public record Result(@Nullable RoomView room) {
    }
}
