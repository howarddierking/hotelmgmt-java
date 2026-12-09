package com.hotel.core.viewbookinglookup;

import com.hotel.core.events.RoomBooked;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/** Builds the Booking Lookup read model: one row per booking, mapping it to its room. */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"bookingId"})
class BookingLookupProjection {

    private final BookingLookupRepository repository;

    BookingLookupProjection(BookingLookupRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomBooked event) {
        repository.add(event.bookingId(), event.roomNumber());
    }
}
