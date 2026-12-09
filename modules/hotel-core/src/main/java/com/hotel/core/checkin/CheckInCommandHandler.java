package com.hotel.core.checkin;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.events.RoomReadied;
import com.hotel.core.shared.BookingNotFound;
import com.hotel.core.shared.HotelTags;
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
import java.time.LocalDate;

/**
 * Checks a guest in. A boundary with three branches, read off the model's three {@code reads}
 * clauses (TR-2): the booking, the guest, and the room.
 *
 * <p>The checks run in the model's order. "Booking not found" comes first, so a wrong email or room
 * never reveals anything about the booking, not even that it was already checked in. The date checks
 * follow, and the room's cleanliness comes last. Today's date comes from the injected {@link Clock},
 * which is in the hotel's time zone, so the stay's first night begins at the hotel's midnight.
 *
 * <p>All five refusals are decided from history: each depends on the booking's or the room's own
 * events, even the date checks, whose dates come from Room Booked.
 */
class CheckInCommandHandler {

    private final Clock clock;

    CheckInCommandHandler(Clock clock) {
        this.clock = clock;
    }

    /** Returns what the Check-in Screen shows the guest: their name and room. */
    @CommandHandler
    CheckedInGuest handle(CheckIn command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        CheckedIn checkedIn = decide(command, state == null ? new State() : state);
        eventAppender.append(checkedIn);
        return new CheckedInGuest(checkedIn.guestName(), checkedIn.roomNumber());
    }

    private CheckedIn decide(CheckIn command, State state) {
        RoomBooked booking = state.booking;
        if (booking == null
                || !booking.email().equals(command.email())
                || booking.roomNumber() != command.roomNumber()
                || state.guestName == null) {
            throw new BookingNotFound();
        }
        if (state.checkedIn) {
            throw new AlreadyCheckedIn();
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(booking.checkIn())) {
            throw new TooEarlyToCheckIn();
        }
        if (!today.isBefore(booking.checkOut())) {
            throw new StayEnded();
        }
        if (state.roomNeedsCleaning) {
            throw new RoomNotReady();
        }
        return new CheckedIn(
                command.bookingId(),
                command.email(),
                state.guestName,
                booking.roomNumber(),
                booking.checkOut(),
                clock.instant());
    }

    /**
     * The Dynamic Consistency Boundary for "may this guest check in to this booking now?".
     *
     * <p>Three branches, OR-ed: the booking's Room Booked and Checked In by booking id, the guest's
     * Registered by email, and the room's Checked Out and Room Readied by room number.
     */
    @EventSourcedEntity
    static final class State {

        private @Nullable RoomBooked booking;
        private boolean checkedIn;
        private @Nullable String guestName;
        /** Checked out since it was last readied. A room never checked out needs no cleaning. */
        private boolean roomNeedsCleaning;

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
        private void evolve(Registered event) {
            guestName = event.name();
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            roomNeedsCleaning = true;
        }

        @EventSourcingHandler
        private void evolve(RoomReadied event) {
            roomNeedsCleaning = false;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(CheckInBoundary boundary) {
            return EventCriteria.either(
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.BOOKING_ID, boundary.bookingId().toString()))
                            .andBeingOneOfTypes(RoomBooked.TYPE, CheckedIn.TYPE),
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.EMAIL, boundary.email()))
                            .andBeingOneOfTypes(Registered.TYPE),
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.ROOM_NUMBER, String.valueOf(boundary.roomNumber())))
                            .andBeingOneOfTypes(CheckedOut.TYPE, RoomReadied.TYPE));
        }
    }
}
