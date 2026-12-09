package com.hotel.core.viewcleaningschedule;

import com.hotel.core.events.RoomBooked;
import com.hotel.core.events.RoomReadied;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.CHECK_IN;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.CLEANER;
import static com.hotel.core.Synthetic.EMAIL;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.booked;
import static com.hotel.core.Synthetic.checkedOut;
import static com.hotel.core.Synthetic.date;
import static com.hotel.core.viewcleaningschedule.CleaningJob.CLEAN;
import static com.hotel.core.viewcleaningschedule.CleaningJob.NEEDS_CLEANING;
import static com.hotel.core.viewcleaningschedule.CleaningJob.SCHEDULED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The view-cleaning-schedule slice, transcribed from the event model. */
class ViewCleaningScheduleTest {

    private final InMemoryCleaningScheduleRepository repository = new InMemoryCleaningScheduleRepository();
    private final CleaningScheduleProjection projection = new CleaningScheduleProjection(repository);
    private final CleaningScheduleQueryHandler queries = new CleaningScheduleQueryHandler(repository);

    @Test
    void schedulesAJobWhenARoomIsBooked() {
        projection.on(booking(BK_001, 101, "2026-09-12"));

        assertThat(schedule()).containsExactly(new CleaningJob(BK_001, 101, date("2026-09-12"), SCHEDULED));
    }

    @Test
    void needsCleaningOnceTheGuestChecksOut() {
        projection.on(booking(BK_001, 101, "2026-09-12"));
        projection.on(checkedOut(BK_001, 101, EMAIL));

        assertThat(schedule()).containsExactly(new CleaningJob(BK_001, 101, date("2026-09-12"), NEEDS_CLEANING));
    }

    @Test
    void cleanOnceTheRoomIsReadied() {
        projection.on(booking(BK_001, 101, "2026-09-12"));
        projection.on(checkedOut(BK_001, 101, EMAIL));
        projection.on(new RoomReadied(101, CLEANER, INSTANT));

        assertThat(schedule()).containsExactly(new CleaningJob(BK_001, 101, date("2026-09-12"), CLEAN));
    }

    @Test
    void readyingDoesntCleanAJobWhoseGuestHasntLeft() {
        projection.on(booked(BK_001, 101, EMAIL, CHECK_IN, CHECK_OUT));
        projection.on(new RoomReadied(101, CLEANER, INSTANT));

        assertThat(schedule())
                .extracting(CleaningJob::bookingId, CleaningJob::roomNumber, CleaningJob::cleaningStatus)
                .containsExactly(tuple(BK_001, 101, SCHEDULED));
    }

    @Test
    void twoBookingsOfARoomAreTwoJobs() {
        projection.on(booking(BK_001, 101, "2026-09-12"));
        projection.on(booking(BK_002, 101, "2026-09-15"));

        assertThat(schedule()).containsExactly(
                new CleaningJob(BK_001, 101, date("2026-09-12"), SCHEDULED),
                new CleaningJob(BK_002, 101, date("2026-09-15"), SCHEDULED));
    }

    // ---------------------------------------------------------------- binding guards

    /** Readying one room leaves another room's dirty job alone. */
    @Test
    void readyingOneRoomLeavesAnotherRoomsJobAlone() {
        projection.on(booking(BK_001, 101, "2026-09-12"));
        projection.on(booking(BK_002, 102, "2026-09-12"));
        projection.on(checkedOut(BK_001, 101, EMAIL));
        projection.on(checkedOut(BK_002, 102, EMAIL));
        projection.on(new RoomReadied(101, CLEANER, INSTANT));

        assertThat(schedule()).extracting(CleaningJob::roomNumber, CleaningJob::cleaningStatus)
                .containsExactly(tuple(101, CLEAN), tuple(102, NEEDS_CLEANING));
    }

    /** A redelivered booking must not reset a job that has moved on. */
    @Test
    void aRedeliveredBookingDoesNotResetTheJob() {
        var booking = booking(BK_001, 101, "2026-09-12");
        projection.on(booking);
        projection.on(checkedOut(BK_001, 101, EMAIL));
        projection.on(booking);

        assertThat(schedule()).extracting(CleaningJob::cleaningStatus).containsExactly(NEEDS_CLEANING);
    }

    /** A redelivered checkout must not make a clean room dirty again. */
    @Test
    void aRedeliveredCheckoutDoesNotDirtyACleanRoom() {
        var checkout = checkedOut(BK_001, 101, EMAIL);
        projection.on(booking(BK_001, 101, "2026-09-12"));
        projection.on(checkout);
        projection.on(new RoomReadied(101, CLEANER, INSTANT));
        projection.on(checkout);

        assertThat(schedule()).extracting(CleaningJob::cleaningStatus).containsExactly(CLEAN);
    }

    private List<CleaningJob> schedule() {
        return queries.handle(new ListCleaningSchedule()).jobs();
    }

    private static RoomBooked booking(java.util.UUID bookingId, int roomNumber, String checkOut) {
        return booked(bookingId, roomNumber, EMAIL, CHECK_IN, date(checkOut));
    }
}
