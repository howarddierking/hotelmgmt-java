package com.hotel.api.checkin;

import com.hotel.api.Fields;
import com.hotel.core.checkin.CheckIn;
import com.hotel.core.checkin.CheckedInGuest;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * HTTP surface for the {@code check_in} slice.
 *
 * <p>Shape validation only. Whether the booking exists and is this guest's, whether it was already
 * checked in, whether today is within the stay and whether the room has been cleaned are all the
 * domain's decisions, and come back as a 409 with the model's code.
 */
public final class CheckInRoutes {

    private final CommandGateway commandGateway;

    public CheckInRoutes(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/check-ins", ctx -> {
            var request = ctx.bodyAsClass(CheckInDtos.CheckInRequest.class);

            var command = new CheckIn(
                    Fields.bookingId(request.bookingId()),
                    Fields.text(request.email(), "email"),
                    Fields.number(request.roomNumber(), "roomNumber"));
            CheckedInGuest guest = commandGateway.sendAndWait(command, CheckedInGuest.class);

            ctx.status(HttpStatus.CREATED)
               .json(new CheckInDtos.CheckInResponse(guest.guestName(), guest.roomNumber()));
        });
    }
}
