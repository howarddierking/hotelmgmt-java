package com.hotel.persistence.trackguestpresence;

import com.hotel.core.trackguestpresence.GuestRosterEntry;
import com.hotel.core.trackguestpresence.GuestRosterRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

/** Postgres adapter for the Guest Roster read model. */
public class JdbcGuestRosterRepository implements GuestRosterRepository {

    private static final String ADD = """
            INSERT INTO guest_roster
                   (booking_id, email, guest_name, room_number, checked_in_at, check_out_by, is_present)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (booking_id) DO NOTHING
            """;

    private static final String MARK_PRESENCE = "UPDATE guest_roster SET is_present = ? WHERE email = ?";

    private static final String REMOVE = "DELETE FROM guest_roster WHERE booking_id = ?";

    private static final String SELECT_ALL = """
            SELECT booking_id, email, guest_name, room_number, checked_in_at, check_out_by, is_present
              FROM guest_roster
             ORDER BY check_out_by, booking_id
            """;

    private final DataSource dataSource;

    public JdbcGuestRosterRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void add(GuestRosterEntry entry) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ADD)) {
            statement.setObject(1, entry.bookingId());
            statement.setString(2, entry.email());
            statement.setString(3, entry.guestName());
            statement.setInt(4, entry.roomNumber());
            statement.setTimestamp(5, Timestamp.from(entry.checkedInAt()));
            statement.setTimestamp(6, Timestamp.from(entry.checkOutBy()));
            statement.setBoolean(7, entry.isPresent());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to add booking " + entry.bookingId() + " to the guest roster", e);
        }
    }

    @Override
    public void markPresence(String email, boolean isPresent) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(MARK_PRESENCE)) {
            statement.setBoolean(1, isPresent);
            statement.setString(2, email);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to record whether a guest is at the hotel", e);
        }
    }

    @Override
    public void remove(UUID bookingId) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(REMOVE)) {
            statement.setObject(1, bookingId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to remove booking " + bookingId + " from the guest roster", e);
        }
    }

    @Override
    public List<GuestRosterEntry> all() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rows = statement.executeQuery()) {
            var entries = new ArrayList<GuestRosterEntry>();
            while (rows.next()) {
                entries.add(new GuestRosterEntry(
                        rows.getObject("booking_id", UUID.class),
                        rows.getString("email"),
                        rows.getString("guest_name"),
                        rows.getInt("room_number"),
                        rows.getTimestamp("checked_in_at").toInstant(),
                        rows.getTimestamp("check_out_by").toInstant(),
                        rows.getBoolean("is_present")));
            }
            return entries;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read the guest roster", e);
        }
    }
}
