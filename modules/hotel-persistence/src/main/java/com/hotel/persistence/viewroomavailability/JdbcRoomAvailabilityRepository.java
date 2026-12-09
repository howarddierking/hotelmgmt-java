package com.hotel.persistence.viewroomavailability;

import com.hotel.core.viewroomavailability.RoomAvailability;
import com.hotel.core.viewroomavailability.RoomAvailabilityRepository;
import org.jspecify.annotations.Nullable;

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
 * Postgres adapter for {@link RoomAvailabilityRepository}.
 *
 * <p>Every statement here is idempotent, because the port says so and because a streaming
 * processor gives at-least-once delivery and a replay re-applies the whole history. Note which
 * shape each write takes and why they differ:
 *
 * <ul>
 *   <li>the seed is {@code ON CONFLICT DO NOTHING}, <strong>not</strong> {@code DO UPDATE} — a
 *       redelivered roll must leave a booked night booked;</li>
 *   <li>the booking is an {@code UPDATE}, so a night that was never seeded stays absent rather
 *       than appearing as a half-populated row. {@code RoomBooked} carries no room type or
 *       capacity, so there is nothing to insert even if that were wanted. It records the booking
 *       in {@code held_by};</li>
 *   <li>an early checkout is an {@code UPDATE} guarded by {@code held_by}, so it frees only the
 *       nights its own booking holds, and a redelivered checkout can't free a night someone has
 *       booked since.</li>
 * </ul>
 *
 * <p>This adapter opens its own connection per call rather than joining the unit of work that
 * updates the tracking token. A crash between the two therefore re-applies the last batch of
 * events on restart — which is exactly the case the idempotence above is for.
 *
 * <p>The night range, room type and capacity predicates live in the query below; the rule that
 * decides which rooms <em>qualify</em> does not. That is counted in the domain — see
 * {@code RoomAvailabilityQueryHandler} — so the load-bearing arithmetic is covered by a test that
 * needs no database.
 */
public class JdbcRoomAvailabilityRepository implements RoomAvailabilityRepository {

    private static final String SEED = """
            INSERT INTO room_availability (room_number, night, room_type, capacity, nightly_rate, is_available)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (room_number, night) DO NOTHING
            """;

    private static final String DELETE_BEFORE =
            "DELETE FROM room_availability WHERE room_number = ? AND night < ?";

    private static final String MARK_UNAVAILABLE = """
            UPDATE room_availability SET is_available = FALSE, held_by = ?
             WHERE room_number = ? AND night = ?
            """;

    private static final String MARK_AVAILABLE = """
            UPDATE room_availability SET is_available = TRUE, held_by = NULL
             WHERE room_number = ? AND night = ? AND held_by = ?
            """;

    private static final String SELECT_NIGHTS = """
            SELECT room_number, night, room_type, capacity, nightly_rate, is_available
              FROM room_availability
             WHERE night >= ? AND night < ?
               AND capacity >= ?
            """;

    private static final String AND_ROOM_TYPE = " AND room_type = ?";

    private static final String ORDER_BY = " ORDER BY room_number, night";

    private final DataSource dataSource;

    public JdbcRoomAvailabilityRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void seedNights(List<RoomAvailability> nights) {
        if (nights.isEmpty()) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SEED)) {
            for (RoomAvailability night : nights) {
                statement.setInt(1, night.roomNumber());
                statement.setObject(2, night.night());
                statement.setString(3, night.roomType());
                statement.setInt(4, night.capacity());
                statement.setBigDecimal(5, night.nightlyRate());
                statement.setBoolean(6, night.isAvailable());
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to seed room availability nights", e);
        }
    }

    @Override
    public void removeNightsBefore(int roomNumber, LocalDate night) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_BEFORE)) {
            statement.setInt(1, roomNumber);
            statement.setObject(2, night);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to trim availability before " + night + " for room " + roomNumber, e);
        }
    }

    @Override
    public void markUnavailable(int roomNumber, List<LocalDate> nights, UUID bookingId) {
        if (nights.isEmpty()) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(MARK_UNAVAILABLE)) {
            for (LocalDate night : nights) {
                statement.setObject(1, bookingId);
                statement.setInt(2, roomNumber);
                statement.setObject(3, night);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to mark nights unavailable for room " + roomNumber, e);
        }
    }

    @Override
    public void markAvailable(int roomNumber, List<LocalDate> nights, UUID bookingId) {
        if (nights.isEmpty()) {
            return;
        }
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(MARK_AVAILABLE)) {
            for (LocalDate night : nights) {
                statement.setInt(1, roomNumber);
                statement.setObject(2, night);
                statement.setObject(3, bookingId);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to give back nights of room " + roomNumber + " held by " + bookingId, e);
        }
    }

    @Override
    public List<RoomAvailability> nightsIn(
            LocalDate fromNight,
            LocalDate untilNight,
            @Nullable String roomType,
            int minimumCapacity
    ) {
        // Two SQL shapes rather than one with a null-tolerant predicate: "any room type" is the
        // absence of a filter, and saying that in SQL keeps the index usable.
        String sql = roomType == null
                ? SELECT_NIGHTS + ORDER_BY
                : SELECT_NIGHTS + AND_ROOM_TYPE + ORDER_BY;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, fromNight);
            statement.setObject(2, untilNight);
            statement.setInt(3, minimumCapacity);
            if (roomType != null) {
                statement.setString(4, roomType);
            }
            try (ResultSet rs = statement.executeQuery()) {
                List<RoomAvailability> nights = new ArrayList<>();
                while (rs.next()) {
                    nights.add(map(rs));
                }
                return List.copyOf(nights);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Failed to read availability between " + fromNight + " and " + untilNight, e);
        }
    }

    private static RoomAvailability map(ResultSet rs) throws SQLException {
        return new RoomAvailability(
                rs.getInt("room_number"),
                rs.getObject("night", LocalDate.class),
                rs.getString("room_type"),
                rs.getInt("capacity"),
                rs.getBigDecimal("nightly_rate"),
                rs.getBoolean("is_available")
        );
    }
}
