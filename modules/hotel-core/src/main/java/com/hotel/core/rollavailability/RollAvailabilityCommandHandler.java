package com.hotel.core.rollavailability;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.shared.HotelTags;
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
import java.util.List;

/**
 * Rolls a room's availability forward. A room never added is refused; a room already seeded
 * through {@code throughNight} is left alone, so the automation repeating itself is harmless.
 *
 * <p>The system assigns {@code rolledAt}, so the handler is given a {@link Clock} rather than
 * reaching for {@code Instant.now()}, the same convention as Book Room.
 */
class RollAvailabilityCommandHandler {

    private final Clock clock;

    RollAvailabilityCommandHandler(Clock clock) {
        this.clock = clock;
    }

    @CommandHandler
    void handle(RollAvailability command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state == null ? new State() : state));
    }

    private List<AvailabilityRolled> decide(RollAvailability command, State state) {
        if (!state.roomAdded) {
            throw new RoomNotFound();
        }
        if (state.seededThrough != null && !state.seededThrough.isBefore(command.throughNight())) {
            return List.of();
        }
        return List.of(new AvailabilityRolled(
                command.roomNumber(),
                command.roomType(),
                command.capacity(),
                command.nightlyRate(),
                command.fromNight(),
                command.throughNight(),
                clock.instant()));
    }

    /** The Dynamic Consistency Boundary for "may this room be rolled, and is it already seeded that far?". */
    @EventSourcedEntity
    static final class State {

        private boolean roomAdded;
        private @Nullable LocalDate seededThrough;

        @EntityCreator
        private State() {
        }

        @EventSourcingHandler
        private void evolve(RoomAdded event) {
            roomAdded = true;
        }

        @EventSourcingHandler
        private void evolve(AvailabilityRolled event) {
            if (seededThrough == null || event.throughNight().isAfter(seededThrough)) {
                seededThrough = event.throughNight();
            }
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(RollTarget room) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.ROOM_NUMBER, room.toString()))
                    .andBeingOneOfTypes(RoomAdded.TYPE, AvailabilityRolled.TYPE);
        }
    }
}
