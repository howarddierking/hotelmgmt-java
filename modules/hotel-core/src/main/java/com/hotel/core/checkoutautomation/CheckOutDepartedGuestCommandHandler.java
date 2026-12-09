package com.hotel.core.checkoutautomation;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
import com.hotel.core.shared.CheckoutTime;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.NotCheckedIn;
import org.axonframework.eventsourcing.annotation.EventCriteriaBuilder;
import org.axonframework.eventsourcing.annotation.EventSourcedEntity;
import org.axonframework.eventsourcing.annotation.EventSourcingHandler;
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator;
import org.axonframework.eventsourcing.annotation.reflection.InjectEntityId;
import org.axonframework.messaging.commandhandling.annotation.CommandHandler;
import org.axonframework.messaging.eventhandling.gateway.EventAppender;
import org.axonframework.messaging.eventstreaming.EventCriteria;
import org.axonframework.messaging.eventstreaming.Tag;
import org.axonframework.modelling.annotation.InjectEntity;
import org.jspecify.annotations.Nullable;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Checks out a guest who has left after their stay ended. It decides from the events, not from the
 * roster the automation read, because the guest may have come back since.
 *
 * <p>Two branches: the booking's Checked In and Checked Out by booking id, and the guest's Checked
 * In, Guest Left Hotel and Guest Arrived at Hotel by email. Where the guest is follows the rule the
 * proximity translator uses: checking in starts them at the hotel, then their latest leaving or
 * arriving says where they are. The events are folded in order, so the latest wins.
 *
 * <p>Three cases emit nothing and refuse nothing, because an automation that repeats itself or races
 * the guest is normal: already checked out, at the hotel, or before 11:00 on the checkout date.
 */
class CheckOutDepartedGuestCommandHandler {

    private final Clock clock;

    CheckOutDepartedGuestCommandHandler(Clock clock) {
        this.clock = clock;
    }

    @CommandHandler
    void handle(CheckOutDepartedGuest command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        // With nothing in the boundary there is no entity at all: nothing was ever checked in.
        if (state == null) {
            throw new NotCheckedIn();
        }
        eventAppender.append(decide(command, state));
    }

    private List<CheckedOut> decide(CheckOutDepartedGuest command, State state) {
        CheckedIn checkedIn = state.checkedIn;
        if (checkedIn == null) {
            throw new NotCheckedIn();
        }
        Instant now = clock.instant();
        if (state.checkedOut
                || state.guestPresent
                || now.isBefore(CheckoutTime.departedDeadline(checkedIn.checkOut(), clock.getZone()))) {
            return List.of();
        }
        return List.of(new CheckedOut(
                command.bookingId(),
                checkedIn.roomNumber(),
                command.email(),
                checkedIn.checkOut(),
                now));
    }

    /** The Dynamic Consistency Boundary for "has this guest left, and is their stay over?". */
    @EventSourcedEntity
    static final class State {

        /**
         * The booking this decision is for. The email branch also brings in the guest's other
         * check-ins, which say where the guest is but not whether this booking was checked in.
         */
        private final UUID bookingId;
        private @Nullable CheckedIn checkedIn;
        private boolean checkedOut;
        private boolean guestPresent;

        /** Always created, with the boundary's identity, so the decision knows which booking is its own. */
        @EntityCreator
        State(@InjectEntityId DepartureBoundary boundary) {
            this.bookingId = boundary.bookingId();
        }

        @EventSourcingHandler
        private void evolve(CheckedIn event) {
            if (event.bookingId().equals(bookingId)) {
                checkedIn = event;
            }
            guestPresent = true;
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            checkedOut = true;
        }

        @EventSourcingHandler
        private void evolve(GuestLeftHotel event) {
            guestPresent = false;
        }

        @EventSourcingHandler
        private void evolve(GuestArrivedAtHotel event) {
            guestPresent = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(DepartureBoundary boundary) {
            return EventCriteria.either(
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.BOOKING_ID, boundary.bookingId().toString()))
                            .andBeingOneOfTypes(CheckedIn.TYPE, CheckedOut.TYPE),
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.EMAIL, boundary.email()))
                            .andBeingOneOfTypes(CheckedIn.TYPE, GuestLeftHotel.TYPE, GuestArrivedAtHotel.TYPE));
        }
    }
}
