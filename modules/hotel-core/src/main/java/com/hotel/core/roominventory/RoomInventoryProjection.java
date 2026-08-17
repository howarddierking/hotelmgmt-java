package com.hotel.core.roominventory;

import com.hotel.core.events.RoomRegistered;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Builds the room read model from the event stream.
 *
 * <p>The sequencing policy keeps events for one room strictly ordered while allowing
 * different rooms to be projected in parallel. Widening it to
 * {@code SequentialPolicy} would be correct but serialises the whole processor; narrowing
 * it incorrectly would let two events for the same room be applied out of order.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomId"})
class RoomInventoryProjection {

    private final RoomViewRepository repository;

    RoomInventoryProjection(RoomViewRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomRegistered event) {
        repository.save(new RoomView(
                event.roomId(),
                event.roomNumber(),
                event.roomType(),
                event.capacity()
        ));
    }
}
