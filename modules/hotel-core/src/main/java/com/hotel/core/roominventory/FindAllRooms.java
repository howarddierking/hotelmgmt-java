package com.hotel.core.roominventory;

import java.util.List;

public record FindAllRooms() {

    public record Result(List<RoomView> rooms) {
    }
}
