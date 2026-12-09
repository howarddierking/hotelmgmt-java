package com.hotel.core.trackfolio;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.FolioSent;
import com.hotel.core.events.FolioSettled;
import com.hotel.core.events.FolioSettlementFailed;
import com.hotel.core.events.RoomBooked;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

import java.time.temporal.ChronoUnit;

/**
 * Builds the Folio: opened at the booking's price, then moved along by check-in, checkout,
 * settlement and sending. Sequenced by booking, which every one of its events carries.
 *
 * <p>Only room charges exist for now. Later charges would arrive as new events adding to
 * {@code totalCharges} here.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"bookingId"})
class FolioProjection {

    private final FolioRepository repository;

    FolioProjection(FolioRepository repository) {
        this.repository = repository;
    }

    @EventHandler
    void on(RoomBooked event) {
        repository.open(new Folio(
                event.bookingId(),
                event.email(),
                null,
                event.roomNumber(),
                event.checkIn(),
                event.checkOut(),
                event.nightlyRate(),
                (int) ChronoUnit.DAYS.between(event.checkIn(), event.checkOut()),
                event.totalCost(),
                event.holdAmount(),
                null,
                null,
                Folio.Status.BOOKED));
    }

    @EventHandler
    void on(CheckedIn event) {
        repository.recordCheckIn(event.bookingId(), event.guestName());
    }

    /** Makes the folio due for settlement. */
    @EventHandler
    void on(CheckedOut event) {
        repository.recordCheckOut(event.bookingId());
    }

    @EventHandler
    void on(FolioSettled event) {
        repository.recordSettled(event.bookingId(), event.nightsCharged(), event.totalCharges(),
                event.capturedAmount(), event.chargedAmount());
    }

    @EventHandler
    void on(FolioSettlementFailed event) {
        repository.recordSettlementFailed(event.bookingId(), event.capturedAmount());
    }

    @EventHandler
    void on(FolioSent event) {
        repository.recordSent(event.bookingId());
    }
}
