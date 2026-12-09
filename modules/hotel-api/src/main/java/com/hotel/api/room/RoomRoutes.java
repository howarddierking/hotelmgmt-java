package com.hotel.api.room;

import com.hotel.api.BadRequestException;
import com.hotel.core.addroom.AddRoom;
import com.hotel.core.viewroomavailability.FindAvailableRooms;
import com.hotel.core.viewroominventory.ListRoomInventory;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * HTTP surface for room inventory and availability — the delivery side of the {@code addroom},
 * {@code view_room_inventory} and {@code view_room_availability} slices.
 *
 * <p>Shape validation only. "Is this room number taken?" is not asked here: that is the write
 * slice's consistency boundary, and checking a read model first would be a race, not a rule.
 * Neither is "does this stay fit inside the booking horizon?": that is answered by the read model
 * having no rows for those nights, and restating it here would be a second copy of a rule that is
 * already enforced (INV-9).
 *
 * <p>What <em>is</em> checked is the shape of the request, so the domain's own guards never have
 * to serve as a caller-facing error: a missing field would throw {@link IllegalArgumentException}
 * inside the command or query — a 500, and correctly so, since by then it is a programming error.
 * Rejecting it here makes it a 400 with a message instead.
 *
 * <p>Dates in the wrong order are not shape. A search with {@code checkOut} on or before
 * {@code checkIn} is refused by the domain as {@code invalid-stay-dates} (a 422), so it is
 * deliberately <em>not</em> checked here — a check here would answer first with a different status
 * and no code.
 */
public final class RoomRoutes {

    private final CommandGateway commandGateway;
    private final QueryGateway queryGateway;

    public RoomRoutes(CommandGateway commandGateway, QueryGateway queryGateway) {
        this.commandGateway = commandGateway;
        this.queryGateway = queryGateway;
    }

    public void register(RoutesConfig routes) {
        routes.post("/api/rooms", ctx -> {
            var request = ctx.bodyAsClass(RoomDtos.AddRoomRequest.class);
            validate(request);

            commandGateway.sendAndWait(new AddRoom(
                    request.roomNumber(),
                    request.floor(),
                    request.roomType().trim(),
                    request.capacity(),
                    request.nightlyRate()));

            ctx.status(HttpStatus.CREATED)
               .json(new RoomDtos.AddRoomResponse(request.roomNumber()));
        });

        routes.get("/api/rooms", ctx -> {
            var result = queryGateway.query(new ListRoomInventory(), ListRoomInventory.Result.class).join();
            ctx.json(RoomDtos.RoomInventoryResponse.from(result.rooms()));
        });

        routes.get("/api/rooms/availability", ctx -> {
            var query = new FindAvailableRooms(
                    requiredRoomType(ctx),
                    requiredCapacity(ctx),
                    requiredDate(ctx, "checkIn"),
                    requiredDate(ctx, "checkOut"));

            var result = queryGateway.query(query, FindAvailableRooms.Result.class).join();

            // An empty list is the honest answer, not a 404: the search succeeded and nothing
            // satisfied it. The screen says so rather than showing a partial list.
            ctx.json(RoomDtos.AvailabilityResponse.from(result.rooms()));
        });
    }

    /**
     * The model states no ranges for the numeric fields, so none are invented (TR-1). What is
     * checked is presence — a field the caller omitted must not become a silent zero.
     */
    private static void validate(RoomDtos.AddRoomRequest request) {
        if (request.roomNumber() == null) {
            throw new BadRequestException("roomNumber is required");
        }
        if (request.floor() == null) {
            throw new BadRequestException("floor is required");
        }
        if (request.roomType() == null || request.roomType().isBlank()) {
            throw new BadRequestException("roomType is required");
        }
        if (request.capacity() == null) {
            throw new BadRequestException("capacity is required");
        }
        if (request.nightlyRate() == null) {
            throw new BadRequestException("nightlyRate is required");
        }
    }

    private static LocalDate requiredDate(Context ctx, String parameter) {
        String value = ctx.queryParam(parameter);
        if (value == null || value.isBlank()) {
            throw new BadRequestException(parameter + " is required");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException(parameter + " must be a date in the form YYYY-MM-DD");
        }
    }

    private static int requiredCapacity(Context ctx) {
        String value = ctx.queryParam("capacity");
        if (value == null || value.isBlank()) {
            throw new BadRequestException("capacity is required");
        }
        int capacity;
        try {
            capacity = Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException("capacity must be a whole number");
        }
        if (capacity < 1) {
            throw new BadRequestException("capacity must be at least 1");
        }
        return capacity;
    }

    /**
     * A room type, or {@code Any}. Absent or blank does not mean Any: it is a malformed search, and
     * the model's {@code room-type-required} code rides on the 400 so the screen can say why.
     */
    private static String requiredRoomType(Context ctx) {
        String value = ctx.queryParam("roomType");
        if (value == null || value.isBlank()) {
            throw new BadRequestException("Choose a room type, or Any", "room-type-required");
        }
        return value.trim();
    }
}
