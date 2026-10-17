package com.hotel.core.extendbookingwindow;

import com.hotel.core.events.BookingWindowExtended;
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
 * Extends the booking window once per week.
 *
 * <p>A week already extended is not refused: the tick is ignored, with nothing emitted and nothing
 * failing, because an external clock delivering twice is normal. An older week arriving late is not
 * this slice's concern; the boundary is one week, and the Booking Window read model keeps the latest.
 */
class ExtendBookingWindowCommandHandler {

    /** How far ahead the window reaches from its week's Monday. The model says 180 days. */
    static final int BOOKING_WINDOW_DAYS = 180;

    @CommandHandler
    void handle(ExtendBookingWindow command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state));
    }

    private List<BookingWindowExtended> decide(ExtendBookingWindow command, @Nullable State state) {
        if (state != null && state.extended) {
            return List.of();
        }
        return List.of(new BookingWindowExtended(
                command.weekOf(), command.weekOf().plusDays(BOOKING_WINDOW_DAYS)));
    }

    /** The Dynamic Consistency Boundary for "has this week already been extended?". */
    @EventSourcedEntity
    static final class State {

        private boolean extended;

        @EntityCreator
        private State() {
        }

        @EventSourcingHandler
        private void evolve(BookingWindowExtended event) {
            extended = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(WeekOf weekOf) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.WEEK_OF, weekOf.toString()))
                    .andBeingOneOfTypes(BookingWindowExtended.TYPE);
        }
    }
}
