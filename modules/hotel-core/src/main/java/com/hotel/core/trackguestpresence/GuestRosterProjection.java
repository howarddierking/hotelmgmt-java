package com.hotel.core.trackguestpresence;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
import com.hotel.core.shared.CheckoutTime;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

import java.time.ZoneId;

/**
 * Builds the Guest Roster: who is staying, and whether they are at the hotel right now.
 *
 * <p>Sequenced by email, which all four events carry: a guest's leaving and returning are matched by
 * email, so they must be applied in order with that guest's check-ins and checkouts.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"email"})
class GuestRosterProjection {

    private final GuestRosterRepository repository;
    private final ZoneId hotelZone;

    /** @param hotelZone the hotel's time zone, which checkout time is in */
    GuestRosterProjection(GuestRosterRepository repository, ZoneId hotelZone) {
        this.repository = repository;
        this.hotelZone = hotelZone;
    }

    /** The guest checked in at the front desk, so they start at the hotel. */
    @EventHandler
    void on(CheckedIn event) {
        repository.add(new GuestRosterEntry(
                event.bookingId(),
                event.email(),
                event.guestName(),
                event.roomNumber(),
                event.checkedInAt(),
                CheckoutTime.checkOutBy(event.checkOut(), hotelZone),
                true));
    }

    @EventHandler
    void on(GuestLeftHotel event) {
        repository.markPresence(event.email(), false);
    }

    @EventHandler
    void on(GuestArrivedAtHotel event) {
        repository.markPresence(event.email(), true);
    }

    @EventHandler
    void on(CheckedOut event) {
        repository.remove(event.bookingId());
    }
}
