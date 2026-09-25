package com.hotel.core.bookroom;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.time.LocalDate;

/**
 * Book a specific room for a stay of {@code [checkIn, checkOut)}.
 *
 * <p>Carries neither {@code bookingId} nor {@code bookedAt}: the model has the system assign both,
 * so a caller cannot supply them. Dates in the wrong order are not guarded here — they are a
 * rule the model refuses by name ({@code invalid-stay-dates}), so the handler refuses them (INV-5)
 * rather than the constructor rejecting them as malformed (INV-2).
 */
public record BookRoom(String email, int roomNumber, LocalDate checkIn, LocalDate checkOut) {

    public BookRoom {
        email = Require.text(email, "email");
        checkIn = Require.present(checkIn, "checkIn");
        checkOut = Require.present(checkOut, "checkOut");
    }

    @TargetEntityId
    private BookingBoundary targetBoundary() {
        return new BookingBoundary(roomNumber, email);
    }
}
