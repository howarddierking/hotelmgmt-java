package com.hotel.core.bookroom;

import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.InvalidStayDates;
import com.hotel.core.shared.RoomNotFound;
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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Books a room for a registered guest, provided no live booking of that room overlaps the stay.
 *
 * <p>The same shape as every other command slice — thin handler, pure {@code decide}, a
 * {@code State} declaring its own boundary. What differs is only that the boundary has two
 * branches, read straight off the model's two {@code reads} clauses (TR-2).
 *
 * <p>The system assigns {@code bookingId} and {@code bookedAt}, so the handler is given where each
 * comes from rather than reaching for {@code UUID.randomUUID()} and {@code Instant.now()} itself.
 * That keeps {@code decide} deterministic, and lets a test fix both.
 */
class BookRoomCommandHandler {

    private final Clock clock;
    private final Supplier<UUID> bookingIds;

    BookRoomCommandHandler(Clock clock, Supplier<UUID> bookingIds) {
        this.clock = clock;
        this.bookingIds = bookingIds;
    }

    /**
     * {@code @Nullable}: an empty boundary is a real case here — it is refused as room-not-found.
     *
     * <p>Returns the assigned {@code bookingId}. The caller cannot supply it, so this is the only
     * way the caller learns which booking it made.
     */
    @CommandHandler
    UUID handle(BookRoom command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        RoomBooked booked = decide(command, state == null ? new State() : state);
        eventAppender.append(booked);
        return booked.bookingId();
    }

    /**
     * Rules decided from the request alone come first: they would refuse this request whatever had
     * happened, so there is no point consulting history for it.
     */
    private RoomBooked decide(BookRoom command, State state) {
        if (!command.checkOut().isAfter(command.checkIn())) {
            throw new InvalidStayDates();
        }
        if (!state.roomAdded) {
            throw new RoomNotFound();
        }
        if (!state.guestRegistered) {
            throw new GuestNotRegistered();
        }
        boolean overlaps = state.liveBookings.values().stream()
                .anyMatch(stay -> stay.overlaps(command.checkIn(), command.checkOut()));
        if (overlaps) {
            throw new RoomUnavailable();
        }
        return new RoomBooked(
                bookingIds.get(),
                command.roomNumber(),
                command.email(),
                command.checkIn(),
                command.checkOut(),
                clock.instant());
    }

    /** A booked stay, half-open: the checkout day is free for the next arrival. */
    private record Stay(LocalDate checkIn, LocalDate checkOut) {

        boolean overlaps(LocalDate otherCheckIn, LocalDate otherCheckOut) {
            return checkIn.isBefore(otherCheckOut) && otherCheckIn.isBefore(checkOut);
        }
    }

    /**
     * The Dynamic Consistency Boundary for "may this guest book this room for these nights?".
     *
     * <p>Two branches, OR-ed: the room's {@code Room Added}, {@code Room Booked} and
     * {@code Checked Out} by room number, and the guest's {@code Registered} by email. The append
     * condition covers both, so a concurrent booking of the same room fails one of the two writers.
     */
    @EventSourcedEntity
    static final class State {

        private boolean roomAdded;
        private boolean guestRegistered;
        /** Bookings of this room that still hold it, by booking id. A checkout removes one. */
        private final Map<UUID, Stay> liveBookings = new HashMap<>();

        @EntityCreator
        private State() {
        }

        @EventSourcingHandler
        private void evolve(RoomAdded event) {
            roomAdded = true;
        }

        @EventSourcingHandler
        private void evolve(Registered event) {
            guestRegistered = true;
        }

        @EventSourcingHandler
        private void evolve(RoomBooked event) {
            liveBookings.put(event.bookingId(), new Stay(event.checkIn(), event.checkOut()));
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            liveBookings.remove(event.bookingId());
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(BookingBoundary boundary) {
            return EventCriteria.either(
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.ROOM_NUMBER, String.valueOf(boundary.roomNumber())))
                            .andBeingOneOfTypes(RoomAdded.TYPE, RoomBooked.TYPE, CheckedOut.TYPE),
                    EventCriteria
                            .havingTags(Tag.of(HotelTags.EMAIL, boundary.email()))
                            .andBeingOneOfTypes(Registered.TYPE));
        }
    }
}
