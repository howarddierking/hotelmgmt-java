package com.hotel.core.sendfolio;

import com.hotel.core.services.EmailGateway;
import com.hotel.core.trackfolio.Folio;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * The folio email, built from the folio row, which holds everything it shows: the guest, the room
 * and stay, the nights charged, and how the charges were paid.
 *
 * <p>The model says what the email shows but not how it is worded; this wording is the binding's,
 * not a rule.
 */
final class FolioEmail {

    static EmailGateway.SendEmail of(Folio folio) {
        String name = folio.guestName() == null ? "Guest" : folio.guestName();
        String body = """
                Dear %s,

                Thank you for staying with us. Here is your folio.

                Booking:        %s
                Room:           %d
                Stay:           %s to %s
                Nights charged: %d at %s
                Total charges:  %s

                Paid from the hold on your card: %s
                Charged to your card:            %s
                """.formatted(
                name,
                folio.bookingId(),
                folio.roomNumber(),
                folio.checkIn(), folio.checkOut(),
                folio.nightsCharged(), folio.nightlyRate().toPlainString(),
                folio.totalCharges().toPlainString(),
                amount(folio.capturedAmount()),
                amount(folio.chargedAmount()));
        return new EmailGateway.SendEmail(
                folio.email(),
                "Your folio for room " + folio.roomNumber(),
                body,
                folio.bookingId());
    }

    private static String amount(@Nullable BigDecimal value) {
        return value == null ? "0.00" : value.toPlainString();
    }

    private FolioEmail() {
    }
}
