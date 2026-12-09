package com.hotel.core.viewcleaningschedule;

import java.util.List;
import java.util.UUID;

/**
 * Port for the Cleaning Schedule read model. Writes are idempotent by contract, and each status
 * change only moves a job forward from the status it names, so a redelivered event never undoes a
 * later one.
 */
public interface CleaningScheduleRepository {

    /** Adds the job, {@code Scheduled}, unless the booking already has one. */
    void schedule(CleaningJob job);

    /** Moves the booking's job from {@code Scheduled} to {@code Needs cleaning}. Any other job is left alone. */
    void markNeedsCleaning(UUID bookingId);

    /** Moves every one of the room's jobs at {@code Needs cleaning} to {@code Clean}. Jobs at any other status are left alone. */
    void markRoomClean(int roomNumber);

    /** Every job, by {@code guestCheckOut}, then {@code roomNumber}. */
    List<CleaningJob> all();
}
