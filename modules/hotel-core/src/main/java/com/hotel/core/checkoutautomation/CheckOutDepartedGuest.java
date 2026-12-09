package com.hotel.core.checkoutautomation;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.util.UUID;

/** Check out a guest who has left after their stay ended. Issued by the Check-out Automation. */
public record CheckOutDepartedGuest(UUID bookingId, String email) {

    public CheckOutDepartedGuest {
        bookingId = Require.present(bookingId, "bookingId");
        email = Require.text(email, "email");
    }

    @TargetEntityId
    private DepartureBoundary targetBoundary() {
        return new DepartureBoundary(bookingId, email);
    }
}
