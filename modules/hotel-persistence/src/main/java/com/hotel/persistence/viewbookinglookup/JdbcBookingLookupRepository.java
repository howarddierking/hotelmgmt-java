package com.hotel.persistence.viewbookinglookup;

import com.hotel.core.viewbookinglookup.BookingLookupRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.OptionalInt;
import java.util.UUID;
import javax.sql.DataSource;

/** Postgres adapter for the Booking Lookup read model. */
public class JdbcBookingLookupRepository implements BookingLookupRepository {

    private static final String ADD = """
            INSERT INTO booking_lookup (booking_id, room_number) VALUES (?, ?)
            ON CONFLICT (booking_id) DO NOTHING
            """;

    private static final String ROOM_OF = "SELECT room_number FROM booking_lookup WHERE booking_id = ?";

    private final DataSource dataSource;

    public JdbcBookingLookupRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void add(UUID bookingId, int roomNumber) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ADD)) {
            statement.setObject(1, bookingId);
            statement.setInt(2, roomNumber);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to add booking " + bookingId + " to the booking lookup", e);
        }
    }

    @Override
    public OptionalInt roomOf(UUID bookingId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ROOM_OF)) {
            statement.setObject(1, bookingId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? OptionalInt.of(rows.getInt("room_number")) : OptionalInt.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to look up booking " + bookingId, e);
        }
    }
}
