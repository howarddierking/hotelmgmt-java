package com.hotel.core.trackfolio;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One row of the Folio read model: a booking's account, what the guest is being charged and where
 * settlement stands.
 *
 * <p>{@code guestName} is null until the guest checks in, and {@code capturedAmount} and
 * {@code chargedAmount} until the folio is settled. Null is that absence, not a default.
 *
 * @param status one of the {@code Status} constants, the model's own words
 */
public record Folio(
        UUID bookingId,
        String email,
        @Nullable String guestName,
        int roomNumber,
        LocalDate checkIn,
        LocalDate checkOut,
        BigDecimal nightlyRate,
        int nightsCharged,
        BigDecimal totalCharges,
        BigDecimal holdAmount,
        @Nullable BigDecimal capturedAmount,
        @Nullable BigDecimal chargedAmount,
        String status
) {

    /** The folio's statuses, in the order a folio moves through them. */
    public static final class Status {
        public static final String BOOKED = "Booked";
        public static final String CHECKED_IN = "Checked in";
        public static final String CHECKED_OUT = "Checked out";
        public static final String SETTLED = "Settled";
        public static final String SETTLEMENT_FAILED = "Settlement failed";
        public static final String SENT = "Sent";

        private Status() {
        }
    }
}
