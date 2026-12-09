package com.hotel.core.viewcleaningschedule;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One row of the Cleaning Schedule: a cleaning job, one per booking, for its room on the guest's
 * checkout date. Two bookings of the same room are two jobs.
 *
 * @param cleaningStatus one of {@link #SCHEDULED}, {@link #NEEDS_CLEANING} or {@link #CLEAN}, the
 *                       model's own words, since the Maintenance UI shows them as they are
 */
public record CleaningJob(UUID bookingId, int roomNumber, LocalDate guestCheckOut, String cleaningStatus) {

    public static final String SCHEDULED = "Scheduled";
    public static final String NEEDS_CLEANING = "Needs cleaning";
    public static final String CLEAN = "Clean";
}
