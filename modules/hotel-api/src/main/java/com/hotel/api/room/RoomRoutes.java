package com.hotel.api.room;

import com.hotel.api.BadRequestException;
import com.hotel.core.addroom.AddRoom;
import com.hotel.core.viewroomavailability.FindAvailableRooms;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * HTTP surface for room inventory and availability — the delivery side of the {@code addroom} and
 * {@code view_room_availability} slices.
 *
 * <p>Shape validation only. "Is this room number taken?" is not asked here: that is the write
 * slice's consistency boundary, and checking a read model first would be a race, not a rule.
 * Neither is "does this stay fit inside the booking horizon?": that is answered by the read model
 * having no rows for those nights, and restating it here would be a second copy of a rule that is
 * already enforced (INV-9).
 *
 * <p>What <em>is</em> checked is the shape of the request, so the domain's own guards never have
 * to serve as a caller-facing error. A search with {@code checkOut} on or before {@code checkIn}
 * would throw {@link IllegalArgumentException} inside {@link FindAvailableRooms} — a 500, and
 * correctly so, since by then it is a programming error. Rejecting it here makes it a 400 with a
 * message instead.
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
                    request.capacity()));

            ctx.status(HttpStatus.CREATED)
               .json(new RoomDtos.AddRoomResponse(request.roomNumber()));
        });

        routes.get("/api/rooms/availability", ctx -> {
            LocalDate checkIn = requiredDate(ctx, "checkIn");
            LocalDate checkOut = requiredDate(ctx, "checkOut");
            if (!checkOut.isAfter(checkIn)) {
                throw new BadRequestException("checkOut must be after checkIn");
            }

            var query = new FindAvailableRooms(
                    optionalRoomType(ctx),
                    requiredCapacity(ctx),
                    checkIn,
                    checkOut);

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
     * Absent or blank means "any type". That is an affordance the model does not declare — the
     * Booking Screen lists {@code roomType} as a field — and is raised against the model rather
     * than treated as something the model already said (TR-1).
     */
    private static @Nullable String optionalRoomType(Context ctx) {
        String value = ctx.queryParam("roomType");
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
