package com.hotel.api.room;

import com.hotel.core.shared.RoomType;
import com.hotel.core.roominventory.RoomView;

import java.util.List;

/**
 * The HTTP wire contract for rooms.
 *
 * <p>These types exist so that the API can be versioned and reshaped without touching the
 * domain, and so that a change to an event or a read model cannot silently alter what
 * clients receive. Mapping is explicit and one-directional, and lives right here.
 */
final class RoomDtos {

    record RegisterRoomRequest(String roomNumber, RoomType roomType, Integer capacity) {
    }

    record RegisterRoomResponse(String roomId) {
    }

    record RoomResponse(String roomId, String roomNumber, RoomType roomType, int capacity) {

        static RoomResponse from(RoomView view) {
            return new RoomResponse(view.roomId().raw(), view.roomNumber(), view.roomType(), view.capacity());
        }

        static List<RoomResponse> from(List<RoomView> views) {
            return views.stream().map(RoomResponse::from).toList();
        }
    }

    private RoomDtos() {
    }
}
