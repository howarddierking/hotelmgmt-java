package com.hotel.core.trackbookingwindow;

import com.hotel.core.events.BookingWindowExtended;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.SequentialPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Builds the Booking Window read model from Booking Window Extended.
 *
 * <p>Sequential: every event writes the same single value, so there is nothing to parallelise.
 */
@SequencingPolicy(type = SequentialPolicy.class)
class BookingWindowProjection {

    private final BookingWindowRepository repository;

    BookingWindowProjection(BookingWindowRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(BookingWindowExtended event) {
        repository.advanceTo(new BookingWindow(event.weekOf(), event.requiredThrough()));
    }
}
