package com.hotel.core.trackavailabilityhorizon;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomAdded;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Builds the Availability Horizon read model: each room, and how far its availability is seeded.
 *
 * <p>Sequenced by room, so a room's Room Added is always applied before its first roll.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class AvailabilityHorizonProjection {

    private final AvailabilityHorizonRepository repository;

    AvailabilityHorizonProjection(AvailabilityHorizonRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomAdded event) {
        repository.addRoom(event.roomNumber(), event.roomType(), event.capacity(), event.nightlyRate());
    }

    @EventHandler
    void on(AvailabilityRolled event) {
        repository.recordSeededThrough(event.roomNumber(), event.throughNight());
    }
}
