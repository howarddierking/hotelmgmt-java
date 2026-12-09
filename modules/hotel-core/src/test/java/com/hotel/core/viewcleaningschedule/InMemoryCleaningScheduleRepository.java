package com.hotel.core.viewcleaningschedule;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The port, held in a map: what a test needs, and the contract the Postgres adapter must keep. */
final class InMemoryCleaningScheduleRepository implements CleaningScheduleRepository {

    private final Map<UUID, CleaningJob> jobs = new ConcurrentHashMap<>();

    @Override
    public void schedule(CleaningJob job) {
        jobs.putIfAbsent(job.bookingId(), job);
    }

    @Override
    public void markNeedsCleaning(UUID bookingId) {
        jobs.computeIfPresent(bookingId, (id, job) -> CleaningJob.SCHEDULED.equals(job.cleaningStatus())
                ? with(job, CleaningJob.NEEDS_CLEANING) : job);
    }

    @Override
    public void markRoomClean(int roomNumber) {
        jobs.replaceAll((id, job) -> job.roomNumber() == roomNumber
                && CleaningJob.NEEDS_CLEANING.equals(job.cleaningStatus()) ? with(job, CleaningJob.CLEAN) : job);
    }

    @Override
    public List<CleaningJob> all() {
        return jobs.values().stream()
                   .sorted(Comparator.comparing(CleaningJob::guestCheckOut).thenComparing(CleaningJob::roomNumber))
                   .toList();
    }

    private static CleaningJob with(CleaningJob job, String status) {
        return new CleaningJob(job.bookingId(), job.roomNumber(), job.guestCheckOut(), status);
    }
}
