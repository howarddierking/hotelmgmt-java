package com.hotel.core.viewcleaningschedule;

import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.events.RoomReadied;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Builds the Cleaning Schedule: a job when a room is booked, which needs cleaning once that booking
 * checks out, and is clean when the room is next readied.
 *
 * <p>Sequenced by room, because Room Readied names only the room: it must be applied after the
 * checkouts that came before it and before those that came after, or it would clean the wrong job.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class CleaningScheduleProjection {

    private final CleaningScheduleRepository repository;

    CleaningScheduleProjection(CleaningScheduleRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomBooked event) {
        repository.schedule(new CleaningJob(event.bookingId(), event.roomNumber(), event.checkOut(), CleaningJob.SCHEDULED));
    }

    @EventHandler
    void on(CheckedOut event) {
        repository.markNeedsCleaning(event.bookingId());
    }

    /** Cleans only the room's jobs that need cleaning; a job whose guest hasn't left is untouched. */
    @EventHandler
    void on(RoomReadied event) {
        repository.markRoomClean(event.roomNumber());
    }
}
