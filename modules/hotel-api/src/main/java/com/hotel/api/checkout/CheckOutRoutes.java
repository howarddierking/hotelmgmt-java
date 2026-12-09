package com.hotel.api.checkout;

import com.hotel.api.Fields;
import com.hotel.core.checkout.CheckOut;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * HTTP surface for the {@code check_out} slice.
 *
 * <p>Shape validation only. Whether the booking exists and is this guest's, and whether it is
 * checked in and not yet out, are the domain's decisions, and come back as a 409 with the model's code.
 */
public final class CheckOutRoutes {

    /** The guest's proof, the same as at check-in: the booking id and the email it was booked with. */
    record CheckOutRequest(String bookingId, String email) {
    }

    private final CommandGateway commandGateway;

    public CheckOutRoutes(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/check-outs", ctx -> {
            var request = ctx.bodyAsClass(CheckOutRequest.class);
            commandGateway.sendAndWait(new CheckOut(
                    Fields.bookingId(request.bookingId()),
                    Fields.text(request.email(), "email")));
            ctx.status(HttpStatus.NO_CONTENT);
        });
    }
}
