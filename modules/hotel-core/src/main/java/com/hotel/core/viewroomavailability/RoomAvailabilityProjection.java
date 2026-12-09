package com.hotel.core.viewroomavailability;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomBooked;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the room-availability read model from the event stream.
 *
 * <p>Three events maintain it. {@code Availability Rolled} extends the calendar forward and trims
 * what has fallen behind; {@code Room Booked} takes nights out of it; {@code Checked Out} gives
 * back the nights an early leaver no longer needs. {@code night} is the one key no event carries,
 * so each handler expands a date range into nights.
 *
 * <p>The sequencing policy keeps events for one room strictly ordered while letting different
 * rooms project in parallel. It is load-bearing here: a roll, a booking and a checkout touching
 * the same night must be applied in the order they happened. {@code SequentialPolicy} would also
 * be correct and would serialise the whole processor.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class RoomAvailabilityProjection {

    private final RoomAvailabilityRepository repository;
    private final ZoneId hotelZone;

    /** @param hotelZone the hotel's time zone, which says what day a checkout happened on. */
    RoomAvailabilityProjection(RoomAvailabilityRepository repository, ZoneId hotelZone) {
        this.repository = repository;
        this.hotelZone = hotelZone;
    }

    /**
     * Seeds one row per night of the rolled window and drops the nights before it.
     *
     * <p>{@code throughNight} is inclusive, and a roll drops the room's nights before
     * {@code fromNight}, both as the model specifies. The trim is what keeps the table bounded.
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
                    event.nightlyRate(),
                    true));
        }
        repository.seedNights(nights);
    }

    /**
     * Takes the nights the stay occupies out of circulation, held by this booking.
     *
     * <p>{@code [checkIn, checkOut)}: the checkout day is not a night, and stays available for the
     * next guest to arrive on.
     */
    @EventHandler
    void on(RoomBooked event) {
        repository.markUnavailable(event.roomNumber(), nightsOf(event.checkIn(), event.checkOut()), event.bookingId());
    }

    /**
     * Gives back the nights an early checkout no longer needs: from the night of the day the guest
     * checked out, in the hotel's time zone, up to but not including the booking's {@code checkOut}.
     * A checkout on or after the {@code checkOut} date frees nothing, and the nights already stayed
     * stay occupied.
     */
    @EventHandler
    void on(CheckedOut event) {
        LocalDate leftOn = event.checkedOutAt().atZone(hotelZone).toLocalDate();
        repository.markAvailable(event.roomNumber(), nightsOf(leftOn, event.checkOut()), event.bookingId());
    }

    private static List<LocalDate> nightsOf(LocalDate from, LocalDate until) {
        var nights = new ArrayList<LocalDate>();
        for (LocalDate night = from; night.isBefore(until); night = night.plusDays(1)) {
            nights.add(night);
        }
        return nights;
    }
}
