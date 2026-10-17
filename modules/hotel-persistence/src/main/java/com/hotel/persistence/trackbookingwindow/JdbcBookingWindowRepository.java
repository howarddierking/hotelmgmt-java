package com.hotel.persistence.trackbookingwindow;

import com.hotel.core.trackbookingwindow.BookingWindow;
import com.hotel.core.trackbookingwindow.BookingWindowRepository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

/** Postgres adapter for the Booking Window read model. */
public class JdbcBookingWindowRepository implements BookingWindowRepository {

    private static final String SELECT = "SELECT week_of, required_through FROM booking_window";

    /** The WHERE on the conflict branch is the "never moves backwards" rule, in one statement. */
    private static final String ADVANCE = """
            INSERT INTO booking_window (id, week_of, required_through)
            VALUES (TRUE, ?, ?)
            ON CONFLICT (id) DO UPDATE
               SET week_of = EXCLUDED.week_of, required_through = EXCLUDED.required_through
             WHERE booking_window.week_of < EXCLUDED.week_of
            """;

    private final DataSource dataSource;

    public JdbcBookingWindowRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<BookingWindow> current() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(SELECT);
             ResultSet row = statement.executeQuery()) {
            if (!row.next()) {
                return Optional.empty();
            }
            return Optional.of(new BookingWindow(
                    row.getObject("week_of", LocalDate.class),
                    row.getObject("required_through", LocalDate.class)));
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read the booking window", e);
        }
    }

    @Override
    public void advanceTo(BookingWindow window) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(ADVANCE)) {
            statement.setObject(1, window.weekOf());
            statement.setObject(2, window.requiredThrough());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to advance the booking window to " + window.weekOf(), e);
        }
    }
}
