package com.hotel.core.viewroominventory;

import com.hotel.core.events.RoomAdded;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Builds the Room Inventory read model: one row per room that has been added.
 *
 * <p>Only Room Added feeds it. Bookings and availability deliberately do not: this is the hotel's
 * inventory, not what is free.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class RoomInventoryProjection {

    private final RoomInventoryRepository repository;

    RoomInventoryProjection(RoomInventoryRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomAdded event) {
        repository.add(new RoomInventoryEntry(
                event.roomNumber(), event.floor(), event.roomType(), event.capacity(), event.nightlyRate()));
    }
}
