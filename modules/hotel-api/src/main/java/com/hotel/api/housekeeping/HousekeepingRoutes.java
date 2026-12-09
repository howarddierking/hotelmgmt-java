package com.hotel.api.housekeeping;

import com.hotel.api.BadRequestException;
import com.hotel.api.Fields;
import com.hotel.core.readyroom.ReadyRoom;
import com.hotel.core.viewcleaningschedule.CleaningJob;
import com.hotel.core.viewcleaningschedule.ListCleaningSchedule;
import io.javalin.config.RoutesConfig;
import io.javalin.http.HttpStatus;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * HTTP surface for the Maintenance UI: the {@code view_cleaning_schedule} and {@code ready_room}
 * slices. Whether a room exists and has anything to clean is the domain's decision.
 */
public final class HousekeepingRoutes {

    record CleaningScheduleResponse(List<Job> jobs) {
    }

    record Job(UUID bookingId, int roomNumber, LocalDate guestCheckOut, String cleaningStatus) {
        static Job from(CleaningJob job) {
            return new Job(job.bookingId(), job.roomNumber(), job.guestCheckOut(), job.cleaningStatus());
        }
    }

    record ReadyRoomRequest(String cleanedBy) {
    }

    private final CommandGateway commandGateway;
    private final QueryGateway queryGateway;

    public HousekeepingRoutes(CommandGateway commandGateway, QueryGateway queryGateway) {
        this.commandGateway = commandGateway;
        this.queryGateway = queryGateway;
    }

    public void register(RoutesConfig routes) {
        routes.get("/api/cleaning-schedule", ctx -> {
            var result = queryGateway.query(new ListCleaningSchedule(), ListCleaningSchedule.Result.class).join();
            ctx.json(new CleaningScheduleResponse(result.jobs().stream().map(Job::from).toList()));
        });

        routes.post("/api/rooms/{roomNumber}/readied", ctx -> {
            var request = ctx.bodyAsClass(ReadyRoomRequest.class);
            commandGateway.sendAndWait(new ReadyRoom(
                    roomNumber(ctx.pathParam("roomNumber")),
                    Fields.text(request.cleanedBy(), "cleanedBy")));
            ctx.status(HttpStatus.CREATED);
        });
    }

    private static int roomNumber(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException("roomNumber must be a whole number");
        }
    }
}
