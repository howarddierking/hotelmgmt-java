package com.hotel.persistence.viewcleaningschedule;

import com.hotel.core.viewcleaningschedule.CleaningJob;
import com.hotel.core.viewcleaningschedule.CleaningScheduleRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Postgres adapter for the Cleaning Schedule read model. Each status change names the status it
 * moves from, so a redelivered event never moves a job backwards.
 */
public class JdbcCleaningScheduleRepository implements CleaningScheduleRepository {

    private static final String SCHEDULE = """
            INSERT INTO cleaning_schedule (booking_id, room_number, guest_check_out, cleaning_status)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (booking_id) DO NOTHING
            """;

    private static final String NEEDS_CLEANING = """
            UPDATE cleaning_schedule SET cleaning_status = ?
             WHERE booking_id = ? AND cleaning_status = ?
            """;

    private static final String ROOM_CLEAN = """
            UPDATE cleaning_schedule SET cleaning_status = ?
             WHERE room_number = ? AND cleaning_status = ?
            """;

    private static final String SELECT_ALL = """
            SELECT booking_id, room_number, guest_check_out, cleaning_status
              FROM cleaning_schedule
             ORDER BY guest_check_out, room_number, booking_id
            """;

    private final DataSource dataSource;

    public JdbcCleaningScheduleRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void schedule(CleaningJob job) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SCHEDULE)) {
            statement.setObject(1, job.bookingId());
            statement.setInt(2, job.roomNumber());
            statement.setObject(3, job.guestCheckOut());
            statement.setString(4, job.cleaningStatus());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to schedule cleaning for booking " + job.bookingId(), e);
        }
    }

    @Override
    public void markNeedsCleaning(UUID bookingId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(NEEDS_CLEANING)) {
            statement.setString(1, CleaningJob.NEEDS_CLEANING);
            statement.setObject(2, bookingId);
            statement.setString(3, CleaningJob.SCHEDULED);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to mark booking " + bookingId + "'s room as needing cleaning", e);
        }
    }

    @Override
    public void markRoomClean(int roomNumber) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ROOM_CLEAN)) {
            statement.setString(1, CleaningJob.CLEAN);
            statement.setInt(2, roomNumber);
            statement.setString(3, CleaningJob.NEEDS_CLEANING);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to mark room " + roomNumber + " clean", e);
        }
    }

    @Override
    public List<CleaningJob> all() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rows = statement.executeQuery()) {
            var jobs = new ArrayList<CleaningJob>();
            while (rows.next()) {
                jobs.add(new CleaningJob(
                        rows.getObject("booking_id", UUID.class),
                        rows.getInt("room_number"),
                        rows.getObject("guest_check_out", LocalDate.class),
                        rows.getString("cleaning_status")));
            }
            return jobs;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read the cleaning schedule", e);
        }
    }
}
