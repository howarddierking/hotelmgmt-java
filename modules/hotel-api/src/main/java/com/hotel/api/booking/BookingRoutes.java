package com.hotel.api.booking;

import com.hotel.api.Fields;
import com.hotel.core.bookroom.BookRoom;
import com.hotel.core.viewbookinglookup.LookUpBookingRoom;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import io.javalin.http.NotFoundResponse;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;

import java.util.UUID;

/**
 * HTTP surface for the {@code book_room} and {@code view_booking_lookup} slices.
 *
 * <p>Shape validation only. Whether the room exists, whether the guest is registered, whether the
 * dates are in order, in the past or too far out, whether the room is free and whether the card is
 * accepted are all the domain's decisions, and come back as a 402, 409 or 422 with the model's code.
 * Checking any of them here would be a second copy of a rule, and for the history-based ones, a race.
 */
public final class BookingRoutes {

    private final CommandGateway commandGateway;
    private final QueryGateway queryGateway;

    public BookingRoutes(CommandGateway commandGateway, QueryGateway queryGateway) {
        this.commandGateway = commandGateway;
        this.queryGateway = queryGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/bookings", ctx -> {
            var request = ctx.bodyAsClass(BookingDtos.BookRoomRequest.class);

            var command = new BookRoom(
                    Fields.text(request.email(), "email"),
                    Fields.number(request.roomNumber(), "roomNumber"),
                    Fields.date(request.checkIn(), "checkIn"),
                    Fields.date(request.checkOut(), "checkOut"),
                    Fields.text(request.cardToken(), "cardToken"));

            UUID bookingId = commandGateway.sendAndWait(command, UUID.class);

            ctx.status(HttpStatus.CREATED)
               .json(new BookingDtos.BookRoomResponse(bookingId));
        });

        // Booking Lookup. A booking the lookup doesn't know is a 404; it may also be one booked a
        // moment ago that the projection hasn't caught up with, which the screen says.
        routes.get("/api/bookings/{bookingId}/room", ctx -> {
            UUID bookingId = Fields.bookingId(ctx.pathParam("bookingId"));
            var result = queryGateway.query(new LookUpBookingRoom(bookingId), LookUpBookingRoom.Result.class).join();
            if (result.roomNumber() == null) {
                throw new NotFoundResponse("No booking with that id");
            }
            ctx.json(new BookingDtos.BookingRoomResponse(bookingId, result.roomNumber()));
        });
    }
}
