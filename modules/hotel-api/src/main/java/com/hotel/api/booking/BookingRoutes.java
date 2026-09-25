package com.hotel.api.booking;

import com.hotel.api.BadRequestException;
import com.hotel.core.bookroom.BookRoom;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/**
 * HTTP surface for the {@code book_room} slice.
 *
 * <p>Shape validation only. Whether the room exists, whether the guest is registered, whether the
 * dates are in order and whether the room is free are all the domain's decisions, and come back as
 * a 409 or 422 with the model's code. Checking any of them here would be a second copy of a rule —
 * and for the history-based ones, a race.
 */
public final class BookingRoutes {

    private final CommandGateway commandGateway;

    public BookingRoutes(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/bookings", ctx -> {
            var request = ctx.bodyAsClass(BookingDtos.BookRoomRequest.class);

            var command = new BookRoom(
                    requiredText(request.email(), "email"),
                    requiredRoomNumber(request.roomNumber()),
                    requiredDate(request.checkIn(), "checkIn"),
                    requiredDate(request.checkOut(), "checkOut"));

            UUID bookingId = commandGateway.sendAndWait(command, UUID.class);

            ctx.status(HttpStatus.CREATED)
               .json(new BookingDtos.BookRoomResponse(bookingId));
        });
    }

    private static String requiredText(@Nullable String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(field + " is required");
        }
        return value.trim();
    }

    private static int requiredRoomNumber(@Nullable Integer value) {
        if (value == null) {
            throw new BadRequestException("roomNumber is required");
        }
        return value;
    }

    private static LocalDate requiredDate(@Nullable String value, String field) {
        String text = requiredText(value, field);
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new BadRequestException(field + " must be a date in the form YYYY-MM-DD");
        }
    }
}
