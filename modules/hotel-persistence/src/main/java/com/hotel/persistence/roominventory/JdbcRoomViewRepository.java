package com.hotel.persistence.roominventory;

import com.hotel.core.shared.RoomType;
import com.hotel.core.roominventory.RoomView;
import com.hotel.core.roominventory.RoomViewRepository;
import com.hotel.core.shared.RoomId;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Postgres adapter for {@link RoomViewRepository}.
 *
 * <p>Writes are upserts. Projections must be idempotent: a streaming processor gives
 * at-least-once delivery, and a replay re-applies the entire history — neither may produce
 * a duplicate-key failure or a double count.
 */
public class JdbcRoomViewRepository implements RoomViewRepository {

    private static final String UPSERT = """
            INSERT INTO room_view (room_id, room_number, room_type, capacity)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (room_id) DO UPDATE SET
                room_number = EXCLUDED.room_number,
                room_type   = EXCLUDED.room_type,
                capacity    = EXCLUDED.capacity
            """;

    private static final String SELECT_BY_ID =
            "SELECT room_id, room_number, room_type, capacity FROM room_view WHERE room_id = ?";

    private static final String SELECT_ALL =
            "SELECT room_id, room_number, room_type, capacity FROM room_view ORDER BY room_number";

    private final DataSource dataSource;

    public JdbcRoomViewRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void save(RoomView room) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(UPSERT)) {
            statement.setString(1, room.roomId().raw());
            statement.setString(2, room.roomNumber());
            statement.setString(3, room.roomType().name());
            statement.setInt(4, room.capacity());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save room view " + room.roomId(), e);
        }
    }

    @Override
    public Optional<RoomView> findById(RoomId roomId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID)) {
            statement.setString(1, roomId.raw());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read room view " + roomId, e);
        }
    }

    @Override
    public List<RoomView> findAll() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rs = statement.executeQuery()) {
            List<RoomView> rooms = new ArrayList<>();
            while (rs.next()) {
                rooms.add(map(rs));
            }
            return List.copyOf(rooms);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to list room views", e);
        }
    }

    private static RoomView map(ResultSet rs) throws SQLException {
        return new RoomView(
                RoomId.of(rs.getString("room_id")),
                rs.getString("room_number"),
                RoomType.valueOf(rs.getString("room_type")),
                rs.getInt("capacity")
        );
    }
}
