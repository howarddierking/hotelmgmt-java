package com.hotel.core.room.read.rooms;

import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

record RoomQueryHandler(RoomViewRepository repository) {

    @QueryHandler
    FindAllRooms.Result handle(FindAllRooms query) {
        return new FindAllRooms.Result(repository.findAll());
    }

    @QueryHandler
    FindRoomById.Result handle(FindRoomById query) {
        return new FindRoomById.Result(repository.findById(query.roomId()).orElse(null));
    }
}
