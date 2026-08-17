package com.hotel.core.registerroom;

import com.hotel.core.events.RoomRegistered;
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

import java.util.List;

/**
 * Reference write slice — <strong>this is the template to copy for every slice of the
 * event model</strong>. See {@code docs/adding-a-slice.md}.
 *
 * <p>The shape is always the same three parts:
 * <ol>
 *   <li>a thin {@code @CommandHandler} that does nothing but source state, decide, and append;</li>
 *   <li>a pure {@code decide} method holding the business rules — no framework types, trivially unit-testable;</li>
 *   <li>an {@code @EventSourcedEntity State} that declares its consistency boundary and folds events into it.</li>
 * </ol>
 */
class RegisterRoomCommandHandler {

    /**
     * The {@code @Nullable} on the entity is load-bearing, not decoration. Axon reads it to
     * decide what an empty consistency boundary means: without it, sourcing a boundary that has
     * no events yet fails with {@code EntityNotFoundException}. For a slice whose whole job is
     * to decide whether something may be created, "no events yet" is the normal case.
     */
    @CommandHandler
    void handle(RegisterRoom command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state));
    }

    private List<RoomRegistered> decide(RegisterRoom command, @Nullable State state) {
        if (state != null && state.registered) {
            throw new RoomNumberAlreadyRegistered(command.roomNumber());
        }
        return List.of(new RoomRegistered(
                command.roomId(),
                command.roomNumber(),
                command.roomType(),
                command.capacity()
        ));
    }

    /**
     * The Dynamic Consistency Boundary for "may this room number be claimed?".
     *
     * <p>State is rebuilt from events on every command, but only from the events the
     * decision actually depends on. Axon then appends the resulting event with a condition
     * asserting that nothing new matched that same boundary in the meantime — so two
     * concurrent attempts to register room 101 cannot both succeed, while registering
     * room 101 and room 102 never contend at all.
     */
    @EventSourcedEntity
    static final class State {

        private boolean registered;

        @EntityCreator
        private State() {
            this.registered = false;
        }

        @EventSourcingHandler
        private void evolve(RoomRegistered event) {
            this.registered = true;
        }

        /**
         * Selects the events that form this boundary.
         *
         * <p>Narrow deliberately. Every extra tag or event type widens the boundary, which
         * costs replay time on each command and creates contention with slices that had no
         * business conflicting with this one. Here we need exactly one fact: has anything
         * ever claimed this room number?
         *
         * <p>(A boundary this simple could also be declared as
         * {@code @EventSourcedEntity(tagKey = HotelTags.ROOM_NUMBER)}. The explicit builder
         * is used here because it is what non-trivial slices — those spanning several tags
         * via {@link EventCriteria#either} — will need.)
         */
        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(RoomNumber roomNumber) {
            // RoomRegistered.TYPE, not RoomRegistered.class.getName(): the criteria must match
            // the name events were *stored* under. Deriving it from the class ties the event
            // store to the Java package, so moving the class silently empties this boundary.
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.ROOM_NUMBER, roomNumber.value()))
                    .andBeingOneOfTypes(RoomRegistered.TYPE);
        }
    }
}
