package com.hotel.api.room;

import com.hotel.api.BadRequestException;
import com.hotel.core.room.read.rooms.FindAllRooms;
import com.hotel.core.room.read.rooms.FindRoomById;
import com.hotel.core.room.write.registerroom.RegisterRoom;
import com.hotel.core.shared.ids.RoomId;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import io.javalin.http.NotFoundResponse;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;

/**
 * HTTP surface for the "rooms" capability — the delivery-side counterpart of the reference
 * slice. Handlers stay this thin on purpose: validate input, translate, dispatch, translate
 * back. Any business rule that appears here is a rule the domain has lost.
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
            var request = ctx.bodyAsClass(RoomDtos.RegisterRoomRequest.class);
            validate(request);

            var roomId = RoomId.random();
            commandGateway.sendAndWait(new RegisterRoom(
                    roomId,
                    request.roomNumber(),
                    request.roomType(),
                    request.capacity()
            ));

            ctx.status(HttpStatus.CREATED)
               .header("Location", "/api/rooms/" + roomId.raw())
               .json(new RoomDtos.RegisterRoomResponse(roomId.raw()));
        });

        routes.get("/api/rooms", ctx -> {
            var result = queryGateway.query(new FindAllRooms(), FindAllRooms.Result.class).join();
            ctx.json(RoomDtos.RoomResponse.from(result.rooms()));
        });

        routes.get("/api/rooms/{roomId}", ctx -> {
            var query = new FindRoomById(RoomId.of(ctx.pathParam("roomId")));
            var result = queryGateway.query(query, FindRoomById.Result.class).join();
            if (result.room() == null) {
                throw new NotFoundResponse("No room with id " + ctx.pathParam("roomId"));
            }
            ctx.json(RoomDtos.RoomResponse.from(result.room()));
        });
    }

    private static void validate(RoomDtos.RegisterRoomRequest request) {
        if (request.roomNumber() == null || request.roomNumber().isBlank()) {
            throw new BadRequestException("roomNumber is required");
        }
        if (request.roomType() == null) {
            throw new BadRequestException("roomType is required");
        }
        if (request.capacity() == null || request.capacity() < 1) {
            throw new BadRequestException("capacity must be at least 1");
        }
    }
}
