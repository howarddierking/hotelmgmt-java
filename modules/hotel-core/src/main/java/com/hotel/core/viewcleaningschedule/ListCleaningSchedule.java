package com.hotel.core.viewcleaningschedule;

import java.util.List;

/** The Maintenance UI's question: what is there to clean, and when? */
public record ListCleaningSchedule() {

    /** Every job, by {@code guestCheckOut}, then {@code roomNumber}. */
    public record Result(List<CleaningJob> jobs) {
    }
}
