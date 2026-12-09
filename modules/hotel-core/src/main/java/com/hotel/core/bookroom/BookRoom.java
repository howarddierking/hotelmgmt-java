package com.hotel.core.bookroom;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.time.LocalDate;

/**
 * Book a specific room for a stay of {@code [checkIn, checkOut)}, paying with the card the payment
 * gateway tokenized as {@code cardToken}.
 *
 * <p>Carries neither {@code bookingId} nor {@code bookedAt}: the model has the system assign both,
 * so a caller cannot supply them. Nor does it carry a price: Book Room prices the stay from the
 * room's rate on Room Added. Dates in the wrong order, in the past or too far out are not guarded
 * here. The model refuses each by name, so the handler refuses them (INV-5) rather than the
 * constructor rejecting them as malformed (INV-2).
 */
public record BookRoom(String email, int roomNumber, LocalDate checkIn, LocalDate checkOut, String cardToken) {

    public BookRoom {
        email = Require.text(email, "email");
        checkIn = Require.present(checkIn, "checkIn");
        checkOut = Require.present(checkOut, "checkOut");
        cardToken = Require.text(cardToken, "cardToken");
    }

    @TargetEntityId
    private BookingBoundary targetBoundary() {
        return new BookingBoundary(roomNumber, email);
    }
}
