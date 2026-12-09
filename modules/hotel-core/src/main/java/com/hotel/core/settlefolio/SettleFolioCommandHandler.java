package com.hotel.core.settlefolio;

import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.FolioSettled;
import com.hotel.core.events.FolioSettlementFailed;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.services.PaymentGateway;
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

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Settles a checked-out booking's folio: works out the charges from the events, then captures the
 * hold and charges any remainder through the payment gateway.
 *
 * <p>One branch: the booking's Room Booked, Checked Out, Folio Settled and Folio Settlement Failed by
 * booking id. The charges come from those events, not from the folio read model.
 *
 * <p>A declined call is recorded, not retried: retrying could repeat a charge against a card that
 * keeps declining. A folio already settled or already failed is left alone.
 *
 * <p><strong>Open against INV-11:</strong> if the capture or charge succeeds and the append then fails,
 * the money is collected with no record of it. The model gives settlement neither a way to undo a
 * capture nor an idempotency key for it. Raised in {@code docs/model-questions.md}.
 */
class SettleFolioCommandHandler {

    private final Clock clock;
    private final PaymentGateway paymentGateway;

    SettleFolioCommandHandler(Clock clock, PaymentGateway paymentGateway) {
        this.clock = clock;
        this.paymentGateway = paymentGateway;
    }

    @CommandHandler
    void handle(SettleFolio command, @InjectEntity @Nullable State state, EventAppender eventAppender) {
        eventAppender.append(settle(command, state == null ? new State() : state));
    }

    private List<Object> settle(SettleFolio command, State state) {
        RoomBooked booking = state.booking;
        CheckedOut checkedOut = state.checkedOut;
        if (booking == null || checkedOut == null) {
            throw new NotCheckedOut();
        }
        if (state.settledOrFailed) {
            return List.of();
        }
        Charges charges = charges(booking, checkedOut);

        var capture = paymentGateway.captureHold(
                new PaymentGateway.CaptureHold(booking.authorizationId(), charges.captureAmount()));
        if (!capture.approved()) {
            return List.of(new FolioSettlementFailed(
                    command.bookingId(), BigDecimal.ZERO.setScale(2), reason(capture.declineReason()), clock.instant()));
        }
        if (charges.chargeAmount().signum() > 0) {
            var charge = paymentGateway.chargeCard(
                    new PaymentGateway.ChargeCard(booking.cardToken(), charges.chargeAmount()));
            if (!charge.approved()) {
                return List.of(new FolioSettlementFailed(
                        command.bookingId(), charges.captureAmount(), reason(charge.declineReason()), clock.instant()));
            }
        }
        return List.of(new FolioSettled(
                command.bookingId(),
                charges.nightsCharged(),
                charges.totalCharges(),
                charges.captureAmount(),
                charges.chargeAmount(),
                charges.releasedAmount(),
                clock.instant()));
    }

    /**
     * The nights the guest stayed, from check-in to the day they checked out in the hotel's time
     * zone, at least one and at most the nights booked, at the booking's rate. The hold covers what
     * it can; anything held beyond the charges is released, and anything beyond the hold is charged.
     */
    Charges charges(RoomBooked booking, CheckedOut checkedOut) {
        LocalDate leftOn = checkedOut.checkedOutAt().atZone(clock.getZone()).toLocalDate();
        long booked = ChronoUnit.DAYS.between(booking.checkIn(), booking.checkOut());
        long stayed = ChronoUnit.DAYS.between(booking.checkIn(), leftOn);
        int nights = (int) Math.max(1, Math.min(booked, stayed));
        BigDecimal total = booking.nightlyRate().multiply(BigDecimal.valueOf(nights)).setScale(2);
        BigDecimal capture = total.min(booking.holdAmount());
        return new Charges(
                nights,
                total,
                capture,
                total.subtract(capture),
                booking.holdAmount().subtract(capture));
    }

    private static String reason(@Nullable String declineReason) {
        return declineReason == null || declineReason.isBlank() ? "Declined" : declineReason;
    }

    record Charges(int nightsCharged, BigDecimal totalCharges, BigDecimal captureAmount,
                   BigDecimal chargeAmount, BigDecimal releasedAmount) {
    }

    /** The Dynamic Consistency Boundary for "is this folio due, and what does it come to?". */
    @EventSourcedEntity
    static final class State {

        private @Nullable RoomBooked booking;
        private @Nullable CheckedOut checkedOut;
        private boolean settledOrFailed;

        @EntityCreator
        State() {
        }

        @EventSourcingHandler
        private void evolve(RoomBooked event) {
            booking = event;
        }

        @EventSourcingHandler
        private void evolve(CheckedOut event) {
            checkedOut = event;
        }

        @EventSourcingHandler
        private void evolve(FolioSettled event) {
            settledOrFailed = true;
        }

        @EventSourcingHandler
        private void evolve(FolioSettlementFailed event) {
            settledOrFailed = true;
        }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(FolioToSettle folio) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.BOOKING_ID, folio.bookingId().toString()))
                    .andBeingOneOfTypes(RoomBooked.TYPE, CheckedOut.TYPE, FolioSettled.TYPE, FolioSettlementFailed.TYPE);
        }
    }
}
