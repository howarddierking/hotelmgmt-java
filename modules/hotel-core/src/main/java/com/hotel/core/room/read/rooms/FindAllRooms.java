package com.hotel.core.room.read.rooms;

import java.util.List;

public record FindAllRooms() {

    public record Result(List<RoomView> rooms) {
    }
}
