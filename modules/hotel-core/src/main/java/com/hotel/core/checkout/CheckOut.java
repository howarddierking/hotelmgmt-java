package com.hotel.core.checkout;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.util.UUID;

/**
 * A guest checks out of their booking, at any time during the stay. The email is the same proof
 * Check-in asks for: it must be the email the booking was made with.
 */
public record CheckOut(UUID bookingId, String email) {

    public CheckOut {
        bookingId = Require.present(bookingId, "bookingId");
        email = Require.text(email, "email");
    }

    @TargetEntityId
    private BookingId targetBooking() {
        return new BookingId(bookingId);
    }
}
