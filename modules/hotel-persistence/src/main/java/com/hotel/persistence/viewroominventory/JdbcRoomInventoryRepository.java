package com.hotel.persistence.viewroominventory;

import com.hotel.core.viewroominventory.RoomInventoryEntry;
import com.hotel.core.viewroominventory.RoomInventoryRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/** Postgres adapter for the Room Inventory read model. */
public class JdbcRoomInventoryRepository implements RoomInventoryRepository {

    private static final String ADD = """
            INSERT INTO room_inventory (room_number, floor, room_type, capacity, nightly_rate)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (room_number) DO NOTHING
            """;

    private static final String SELECT_ALL =
            "SELECT room_number, floor, room_type, capacity, nightly_rate FROM room_inventory ORDER BY room_number";

    private final DataSource dataSource;

    public JdbcRoomInventoryRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void add(RoomInventoryEntry room) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ADD)) {
            statement.setInt(1, room.roomNumber());
            statement.setInt(2, room.floor());
            statement.setString(3, room.roomType());
            statement.setInt(4, room.capacity());
            statement.setBigDecimal(5, room.nightlyRate());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to add room " + room.roomNumber() + " to the inventory", e);
        }
    }

    @Override
    public List<RoomInventoryEntry> all() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rows = statement.executeQuery()) {
            var rooms = new ArrayList<RoomInventoryEntry>();
            while (rows.next()) {
                rooms.add(new RoomInventoryEntry(
                        rows.getInt("room_number"),
                        rows.getInt("floor"),
                        rows.getString("room_type"),
                        rows.getInt("capacity"),
                        rows.getBigDecimal("nightly_rate")));
            }
            return rooms;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read the room inventory", e);
        }
    }
}
