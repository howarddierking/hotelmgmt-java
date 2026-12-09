package com.hotel.persistence.trackavailabilityhorizon;

import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonEntry;
import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/** Postgres adapter for the Availability Horizon read model. */
public class JdbcAvailabilityHorizonRepository implements AvailabilityHorizonRepository {

    private static final String ADD_ROOM = """
            INSERT INTO availability_horizon (room_number, room_type, capacity, nightly_rate)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (room_number) DO NOTHING
            """;

    /** Postgres's GREATEST ignores NULL, so an unseeded room takes the new value and a seeded one keeps the later. */
    private static final String RECORD_SEEDED_THROUGH =
            "UPDATE availability_horizon SET seeded_through = GREATEST(seeded_through, ?) WHERE room_number = ?";

    private static final String SELECT_ALL = """
            SELECT room_number, room_type, capacity, nightly_rate, seeded_through
              FROM availability_horizon
             ORDER BY room_number
            """;

    private final DataSource dataSource;

    public JdbcAvailabilityHorizonRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void addRoom(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ADD_ROOM)) {
            statement.setInt(1, roomNumber);
            statement.setString(2, roomType);
            statement.setInt(3, capacity);
            statement.setBigDecimal(4, nightlyRate);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to add room " + roomNumber + " to the availability horizon", e);
        }
    }

    @Override
    public void recordSeededThrough(int roomNumber, LocalDate throughNight) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(RECORD_SEEDED_THROUGH)) {
            statement.setObject(1, throughNight);
            statement.setInt(2, roomNumber);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to record room " + roomNumber + " seeded through " + throughNight, e);
        }
    }

    @Override
    public List<AvailabilityHorizonEntry> all() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rows = statement.executeQuery()) {
            var rooms = new ArrayList<AvailabilityHorizonEntry>();
            while (rows.next()) {
                rooms.add(new AvailabilityHorizonEntry(
                        rows.getInt("room_number"),
                        rows.getString("room_type"),
                        rows.getInt("capacity"),
                        rows.getBigDecimal("nightly_rate"),
                        rows.getObject("seeded_through", LocalDate.class)));
            }
            return rooms;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read the availability horizon", e);
        }
    }
}
