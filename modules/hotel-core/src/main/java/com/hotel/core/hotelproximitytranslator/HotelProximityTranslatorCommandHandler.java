package com.hotel.core.hotelproximitytranslator;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Records a checked-in guest leaving or returning to the hotel, and only that. A position from a
 * guest who isn't checked in, or one that doesn't change where they are, emits nothing and refuses
 * nothing: a position feed repeats itself constantly.
 *
 * <p>One branch: the guest's Checked In, Checked Out, Guest Left Hotel and Guest Arrived at Hotel by
 * email. A guest is checked in when their latest Checked In has no Checked Out after it. Checking in
 * starts them at the hotel; after that their latest leaving or arriving says where they are.
 */
class HotelProximityTranslatorCommandHandler {

    private final HotelGrounds grounds;

    HotelProximityTranslatorCommandHandler(HotelGrounds grounds) {
        this.grounds = grounds;
    }

    @CommandHandler
    void handle(HotelProximityTranslator command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(decide(command, state == null ? new State() : state));
    }

    private List<Object> decide(HotelProximityTranslator command, State state) {
        if (!state.checkedIn()) {
            return List.of();
        }
        boolean seenInside = grounds.contains(command.latitude(), command.longitude());
        if (seenInside == state.atHotel) {
            return List.of();
        }
        return seenInside
                ? List.of(new GuestArrivedAtHotel(command.email(), command.observedAt()))
                : List.of(new GuestLeftHotel(command.email(), command.observedAt()));
    }

    /** The Dynamic Consistency Boundary for "where is this guest, and are they staying here?". */
    @EventSourcedEntity
    static final class State {

        /** Every booking checked in and not yet checked out: a guest may hold several at once. */
        private final Set<UUID> checkedInBookings = new HashSet<>();
        private boolean atHotel;

        @EntityCreator
        State() {
        }

        boolean checkedIn() {
            return !checkedInBookings.isEmpty();
        }

        @EventSourcingHandler
        private void evolve(CheckedIn event) {
            checkedInBookings.add(event.bookingId());
            atHotel = true;
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            checkedInBookings.remove(event.bookingId());
        }

        @EventSourcingHandler
        private void evolve(GuestLeftHotel event) {
            atHotel = false;
        }

        @EventSourcingHandler
        private void evolve(GuestArrivedAtHotel event) {
            atHotel = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(Guest guest) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.EMAIL, guest.email()))
                    .andBeingOneOfTypes(CheckedIn.TYPE, CheckedOut.TYPE, GuestLeftHotel.TYPE, GuestArrivedAtHotel.TYPE);
        }
    }
}
