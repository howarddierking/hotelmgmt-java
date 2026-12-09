package com.hotel.core.sendfolio;

import com.hotel.core.events.FolioSent;
import com.hotel.core.events.FolioSettled;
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
import java.util.List;

/**
 * Records that a folio was sent. One branch: the booking's Folio Settled and Folio Sent by booking
 * id. A folio already recorded as sent is left alone; one never settled is refused.
 */
class RecordFolioSentCommandHandler {

    private final Clock clock;

    RecordFolioSentCommandHandler(Clock clock) {
        this.clock = clock;
    }

    @CommandHandler
    void handle(RecordFolioSent command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state == null ? new State() : state));
    }

    private List<FolioSent> decide(RecordFolioSent command, State state) {
        if (!state.settled) {
            throw new FolioNotSettled();
        }
        if (state.sent) {
            return List.of();
        }
        return List.of(new FolioSent(command.bookingId(), command.email(), command.messageId(), clock.instant()));
    }

    /** The Dynamic Consistency Boundary for "is this folio settled, and already sent?". */
    @EventSourcedEntity
    static final class State {

        private boolean settled;
        private boolean sent;

        @EntityCreator
        State() {
        }

        @EventSourcingHandler
        private void evolve(FolioSettled event) {
            settled = true;
        }

        @EventSourcingHandler
        private void evolve(FolioSent event) {
            sent = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(FolioToSend folio) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.BOOKING_ID, folio.bookingId().toString()))
                    .andBeingOneOfTypes(FolioSettled.TYPE, FolioSent.TYPE);
        }
    }
}
