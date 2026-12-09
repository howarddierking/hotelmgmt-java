package com.hotel.core.checkout;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.BookingNotFound;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.NotCheckedIn;
import org.axonframework.eventsourcing.annotation.EventCriteriaBuilder;
import org.axonframework.eventsourcing.annotation.EventSourcedEntity;
import org.axonframework.eventsourcing.annotation.EventSourcingHandler;
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator;
import org.axonframework.messaging.commandhandling.annotation.CommandHandler;
import org.axonframework.messaging.eventhandling.gateway.EventAppender;
import org.axonframework.messaging.eventstreaming.EventCriteria;
import org.axonframework.messaging.eventstreaming.Tag;
import org.axonframework.modelling.annotation.InjectEntity;
import org.jspecify.annotations.Nullable;

import java.time.Clock;

/**
 * Checks a guest out at their own request. One branch: the booking's Room Booked, Checked In and
 * Checked Out by booking id.
 *
 * <p>There is no date rule. A guest may leave before the stay ends; Room Availability then gives
 * back the nights they no longer need. {@code checkedOutAt} is the time from the injected clock.
 */
class CheckOutCommandHandler {

    private final Clock clock;

    CheckOutCommandHandler(Clock clock) {
        this.clock = clock;
    }

    @CommandHandler
    void handle(CheckOut command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state == null ? new State() : state));
    }

    private CheckedOut decide(CheckOut command, State state) {
        RoomBooked booking = state.booking;
        if (booking == null || !booking.email().equals(command.email())) {
            throw new BookingNotFound();
        }
        if (!state.checkedIn) {
            throw new NotCheckedIn();
        }
        if (state.checkedOut) {
            throw new AlreadyCheckedOut();
        }
        return new CheckedOut(
                command.bookingId(),
                booking.roomNumber(),
                booking.email(),
                booking.checkOut(),
                clock.instant());
    }

    /** The Dynamic Consistency Boundary for "may this booking be checked out?". */
    @EventSourcedEntity
    static final class State {

        private @Nullable RoomBooked booking;
        private boolean checkedIn;
        private boolean checkedOut;

        @EntityCreator
        private State() {
        }

        @EventSourcingHandler
        private void evolve(RoomBooked event) {
            booking = event;
        }

        @EventSourcingHandler
        private void evolve(CheckedIn event) {
            checkedIn = true;
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            checkedOut = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(BookingId booking) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.BOOKING_ID, booking.value().toString()))
                    .andBeingOneOfTypes(RoomBooked.TYPE, CheckedIn.TYPE, CheckedOut.TYPE);
        }
    }
}
