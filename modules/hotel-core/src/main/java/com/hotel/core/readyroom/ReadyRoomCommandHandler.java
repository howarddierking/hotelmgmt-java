package com.hotel.core.readyroom;

import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomReadied;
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

/**
 * Marks a room clean after a checkout. One branch: the room's Room Added, Checked Out and Room
 * Readied by room number. A room has something to clean when it has been checked out since it
 * was last readied; the events are folded in order, so the latest of the two wins.
 */
class ReadyRoomCommandHandler {

    private final Clock clock;

    ReadyRoomCommandHandler(Clock clock) {
        this.clock = clock;
    }

    @CommandHandler
    void handle(ReadyRoom command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state == null ? new State() : state));
    }

    private RoomReadied decide(ReadyRoom command, State state) {
        if (!state.roomAdded) {
            throw new RoomNotFound();
        }
        if (!state.needsCleaning) {
            throw new RoomAlreadyClean();
        }
        return new RoomReadied(command.roomNumber(), command.cleanedBy(), clock.instant());
    }

    /** The Dynamic Consistency Boundary for "does this room have anything to clean?". */
    @EventSourcedEntity
    static final class State {

        private boolean roomAdded;
        private boolean needsCleaning;

        @EntityCreator
        private State() {
        }

        @EventSourcingHandler
        private void evolve(RoomAdded event) {
            roomAdded = true;
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            needsCleaning = true;
        }

        @EventSourcingHandler
        private void evolve(RoomReadied event) {
            needsCleaning = false;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(RoomToReady room) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.ROOM_NUMBER, String.valueOf(room.roomNumber())))
                    .andBeingOneOfTypes(RoomAdded.TYPE, CheckedOut.TYPE, RoomReadied.TYPE);
        }
    }
}
