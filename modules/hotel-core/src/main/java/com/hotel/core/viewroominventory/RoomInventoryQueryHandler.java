package com.hotel.core.viewroominventory;

import org.axonframework.messaging.queryhandling.annotation.QueryHandler;

/** Answers the Room Management screen from the Room Inventory read model. */
record RoomInventoryQueryHandler(RoomInventoryRepository repository) {

    @QueryHandler
    ListRoomInventory.Result handle(ListRoomInventory query) {
        return new ListRoomInventory.Result(repository.all());
    }
}
