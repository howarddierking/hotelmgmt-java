package com.hotel.core.viewroomavailability;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomBooked;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the room-availability read model from the event stream.
 *
 * <p>Two events maintain it, and they do opposite things. {@code Availability Rolled} extends the
 * calendar forward and trims what has fallen behind; {@code Room Booked} takes nights out of it.
 * {@code book_room} writes Room Booked, but nothing writes Availability Rolled until
 * {@code roll_availability} exists. A booking only marks nights a roll has seeded, so in a running
 * system this read model stays empty until then.
 *
 * <p>The sequencing policy keeps events for one room strictly ordered while letting different
 * rooms project in parallel. It is load-bearing here in a way it was not for a simple upsert
 * projection: a roll and a booking touching the same night must be applied in the order they
 * happened, or a re-seed could hand back a night a booking had taken. {@code SequentialPolicy}
 * would also be correct and would serialise the whole processor.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class RoomAvailabilityProjection {

    private final RoomAvailabilityRepository repository;

    RoomAvailabilityProjection(RoomAvailabilityRepository repository) {
        this.repository = repository;
    }

    /**
     * Seeds one row per night of the rolled window and drops the nights that have passed.
     *
     * <p>{@code throughNight} is inclusive, and a roll drops the room's nights before
     * {@code fromNight} — both as the model specifies. The trim is what keeps the table bounded: without it, every night ever rolled would
     * accumulate, and a search for a stay in the past would start matching rooms again.
     */
    @EventHandler
    void on(AvailabilityRolled event) {
        repository.removeNightsBefore(event.roomNumber(), event.fromNight());

        var nights = new ArrayList<RoomAvailability>();
        for (LocalDate night = event.fromNight();
             !night.isAfter(event.throughNight());
             night = night.plusDays(1)) {
            nights.add(new RoomAvailability(
                    event.roomNumber(),
                    night,
                    event.roomType(),
                    event.capacity(),
                    true));
        }
        repository.seedNights(nights);
    }

    /**
     * Takes the nights the stay occupies out of circulation.
     *
     * <p>{@code [checkIn, checkOut)} — the checkout day is not a night, and stays available for
     * the next guest to arrive on.
     */
    @EventHandler
    void on(RoomBooked event) {
        repository.markUnavailable(event.roomNumber(), nightsOf(event.checkIn(), event.checkOut()));
    }

    private static List<LocalDate> nightsOf(LocalDate checkIn, LocalDate checkOut) {
        var nights = new ArrayList<LocalDate>();
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            nights.add(night);
        }
        return nights;
    }
}
