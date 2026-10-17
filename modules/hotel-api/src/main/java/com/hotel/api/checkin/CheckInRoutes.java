package com.hotel.api.checkin;

import com.hotel.api.BadRequestException;
import com.hotel.core.checkin.CheckIn;
import com.hotel.core.checkin.CheckedInGuest;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * HTTP surface for the {@code check_in} slice.
 *
 * <p>Shape validation only. Whether the booking exists and is this guest's, whether it was already
 * checked in, and whether today is within the stay are all the domain's decisions, and come back as
 * a 409 with the model's code.
 */
public final class CheckInRoutes {

    private final CommandGateway commandGateway;

    public CheckInRoutes(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/check-ins", ctx -> {
            var request = ctx.bodyAsClass(CheckInDtos.CheckInRequest.class);

            var command = new CheckIn(requiredBookingId(request.bookingId()), requiredText(request.email(), "email"));
            CheckedInGuest guest = commandGateway.sendAndWait(command, CheckedInGuest.class);

            ctx.status(HttpStatus.CREATED)
               .json(new CheckInDtos.CheckInResponse(guest.guestName(), guest.roomNumber()));
        });
    }

    private static UUID requiredBookingId(@Nullable String value) {
        String text = requiredText(value, "bookingId");
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("bookingId must be a booking id like 3f2c9e1a-…");
        }
    }

    private static String requiredText(@Nullable String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(field + " is required");
        }
        return value.trim();
    }
}
