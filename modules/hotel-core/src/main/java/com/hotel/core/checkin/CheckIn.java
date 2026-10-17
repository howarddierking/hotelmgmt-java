package com.hotel.core.checkin;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.util.UUID;

/**
 * Check a guest in for their booking. The email is the guest's proof that the booking is theirs:
 * it must be the email the booking was made with.
 */
public record CheckIn(UUID bookingId, String email) {

    public CheckIn {
        bookingId = Require.present(bookingId, "bookingId");
        email = Require.text(email, "email");
    }

    @TargetEntityId
    private CheckInBoundary targetBoundary() {
        return new CheckInBoundary(bookingId, email);
    }
}
