package com.hotel.core.addroom;

import com.hotel.core.events.RoomAdded;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.RoomTypes;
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

import java.util.List;

/**
 * Adds a room to inventory, at most one per room number.
 *
 * <p>Structurally identical to {@code RegisterCommandHandler} — thin handler, pure {@code decide},
 * {@code State} declaring its own boundary. That sameness is the point: the shape is the binding's
 * mapping of a Command-pattern slice, not something re-decided per slice.
 */
class AddRoomCommandHandler {

    /**
     * {@code @Nullable} is load-bearing: for a slice whose whole job is to decide whether a room
     * may be created, "no events yet" is the normal case, not an error.
     */
    @CommandHandler
    void handle(AddRoom command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state));
    }

    private List<RoomAdded> decide(AddRoom command, @Nullable State state) {
        if (RoomTypes.isAny(command.roomType())) {
            throw new RoomTypeReserved();
        }
        if (state != null && state.added) {
            throw new RoomAlreadyExists();
        }
        return List.of(new RoomAdded(
                command.roomNumber(),
                command.floor(),
                command.roomType(),
                command.capacity(),
                command.nightlyRate()));
    }

    /**
     * The Dynamic Consistency Boundary for "may this room number be used?".
     *
     * <p>One tag, one event type — the narrowest boundary that answers the question (INV-3). Two
     * managers adding different room numbers never contend; two adding the same one do, and one
     * loses.
     */
    @EventSourcedEntity
    static final class State {

        private boolean added;

        @EntityCreator
        private State() {
            this.added = false;
        }

        @EventSourcingHandler
        private void evolve(RoomAdded event) {
            this.added = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(RoomNumber roomNumber) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.ROOM_NUMBER, roomNumber.toString()))
                    .andBeingOneOfTypes(RoomAdded.TYPE);
        }
    }
}
