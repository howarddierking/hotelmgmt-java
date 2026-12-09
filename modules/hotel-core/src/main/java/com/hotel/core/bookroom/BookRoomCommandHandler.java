package com.hotel.core.bookroom;

import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.Registered;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.services.PaymentGateway;
import com.hotel.core.shared.HotelTags;
import com.hotel.core.shared.InvalidStayDates;
import com.hotel.core.shared.RoomNotFound;
import org.axonframework.eventsourcing.annotation.EventCriteriaBuilder;
import org.axonframework.eventsourcing.annotation.EventSourcedEntity;
import org.axonframework.eventsourcing.annotation.EventSourcingHandler;
import org.axonframework.eventsourcing.annotation.reflection.EntityCreator;
import org.axonframework.messaging.commandhandling.annotation.CommandHandler;
import org.axonframework.messaging.core.unitofwork.ProcessingContext;
import org.axonframework.messaging.eventhandling.gateway.EventAppender;
import org.axonframework.messaging.eventstreaming.EventCriteria;
import org.axonframework.messaging.eventstreaming.Tag;
import org.axonframework.modelling.annotation.InjectEntity;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Books a room for a registered guest, prices the stay, and secures it with a hold on the card.
 *
 * <p>The same shape as every other command slice — thin handler, pure {@code decide}, a
 * {@code State} declaring its own boundary — with one addition: between deciding and appending, it
 * asks the payment gateway for an authorization hold. {@code decide} makes every check the model
 * lists except the last, and prices the stay. Only a booking that passes them all reaches the
 * gateway, which is why {@code card-declined} is checked last.
 *
 * <p><strong>The hold is an effect outside the hotel</strong>, so if the booking can't be appended
 * after the hold was placed (the room was taken in the meantime, and the append condition fails),
 * the handler voids the hold (INV-11). The guest's card is not left reserving money for a stay they
 * don't have. That is the handler's job, not an event's, as the model says.
 *
 * <p>The system assigns {@code bookingId} and {@code bookedAt}, and today comes from the same clock,
 * in the hotel's time zone.
 */
class BookRoomCommandHandler {

    private static final Logger logger = LoggerFactory.getLogger(BookRoomCommandHandler.class);

    /** The hotel takes bookings up to six months out, the same 180 days the booking window seeds. */
    static final int BOOKING_WINDOW_DAYS = 180;

    /** The share of the stay's cost held on the card at booking. */
    private static final BigDecimal HOLD_SHARE = new BigDecimal("0.75");

    private final Clock clock;
    private final Supplier<UUID> bookingIds;
    private final PaymentGateway paymentGateway;

    BookRoomCommandHandler(Clock clock, Supplier<UUID> bookingIds, PaymentGateway paymentGateway) {
        this.clock = clock;
        this.bookingIds = bookingIds;
        this.paymentGateway = paymentGateway;
    }

    /**
     * {@code @Nullable}: an empty boundary is a real case here — it is refused as room-not-found.
     *
     * <p>Returns the assigned {@code bookingId}. The caller cannot supply it, so this is the only
     * way the caller learns which booking it made.
     */
    @CommandHandler
    UUID handle(BookRoom command, @InjectEntity @Nullable State state,
                EventAppender eventAppender, ProcessingContext context) {
        PricedStay stay = decide(command, state == null ? new State() : state, LocalDate.now(clock));

        var hold = paymentGateway.authorizeHold(
                new PaymentGateway.AuthorizeHold(command.cardToken(), stay.holdAmount()));
        if (!hold.approved() || hold.authorizationId() == null) {
            throw new CardDeclined();
        }
        String authorizationId = hold.authorizationId();
        context.onError((ctx, phase, error) -> voidHold(authorizationId, error));

        RoomBooked booked = new RoomBooked(
                bookingIds.get(),
                command.roomNumber(),
                command.email(),
                command.checkIn(),
                command.checkOut(),
                command.cardToken(),
                stay.nightlyRate(),
                stay.totalCost(),
                stay.holdAmount(),
                authorizationId,
                clock.instant());
        eventAppender.append(booked);
        return booked.bookingId();
    }

    /** Every check but the card, in the model's order, and the price of the stay. */
    static PricedStay decide(BookRoom command, State state, LocalDate today) {
        if (state.nightlyRate == null) {
            throw new RoomNotFound();
        }
        if (!state.guestRegistered) {
            throw new GuestNotRegistered();
        }
        if (!command.checkOut().isAfter(command.checkIn())) {
            throw new InvalidStayDates();
        }
        if (command.checkIn().isBefore(today)) {
            throw new StayInPast();
        }
        if (command.checkOut().isAfter(today.plusDays(BOOKING_WINDOW_DAYS))) {
            throw new BookingWindowExceeded();
        }
        boolean overlaps = state.liveBookings.values().stream()
                .anyMatch(stay -> stay.overlaps(command.checkIn(), command.checkOut()));
        if (overlaps) {
            throw new RoomUnavailable();
        }
        long nights = ChronoUnit.DAYS.between(command.checkIn(), command.checkOut());
        BigDecimal totalCost = state.nightlyRate.multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal holdAmount = totalCost.multiply(HOLD_SHARE).setScale(2, RoundingMode.HALF_UP);
        return new PricedStay(state.nightlyRate, totalCost, holdAmount);
    }

    /**
     * Releases a hold whose booking was not saved. A failure to void is logged, not thrown: the
     * booking has already failed for its own reason, which is the one the caller needs to see.
     */
    private void voidHold(String authorizationId, Throwable cause) {
        try {
            var reply = paymentGateway.voidHold(new PaymentGateway.VoidHold(authorizationId));
            if (!reply.approved()) {
                logger.error("Payment gateway refused to void hold {} after the booking failed", authorizationId);
            }
        } catch (RuntimeException e) {
            logger.error("Could not void hold {} after the booking failed ({})", authorizationId, cause.toString(), e);
        }
    }

    /** What the stay costs, worked out before the gateway is asked. */
    record PricedStay(BigDecimal nightlyRate, BigDecimal totalCost, BigDecimal holdAmount) {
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

        /** The room's rate from Room Added; null until the room has been added. */
        private @Nullable BigDecimal nightlyRate;
        private boolean guestRegistered;
        /** Bookings of this room that still hold it, by booking id. A checkout removes one. */
        private final Map<UUID, Stay> liveBookings = new HashMap<>();

        @EntityCreator
        State() {
        }

        @EventSourcingHandler
        private void evolve(RoomAdded event) {
            nightlyRate = event.nightlyRate();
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
