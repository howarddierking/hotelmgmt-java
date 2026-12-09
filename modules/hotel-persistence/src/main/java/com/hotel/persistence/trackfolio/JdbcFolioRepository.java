package com.hotel.persistence.trackfolio;

import com.hotel.core.trackfolio.Folio;
import com.hotel.core.trackfolio.FolioRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;

import static com.hotel.core.trackfolio.Folio.Status.BOOKED;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_IN;
import static com.hotel.core.trackfolio.Folio.Status.CHECKED_OUT;
import static com.hotel.core.trackfolio.Folio.Status.SENT;
import static com.hotel.core.trackfolio.Folio.Status.SETTLED;
import static com.hotel.core.trackfolio.Folio.Status.SETTLEMENT_FAILED;

/**
 * Postgres adapter for the Folio read model. Every status change names the statuses it moves from,
 * so a redelivered event never takes a folio back.
 */
public class JdbcFolioRepository implements FolioRepository {

    private static final String OPEN = """
            INSERT INTO folio (booking_id, email, guest_name, room_number, check_in, check_out, nightly_rate,
                               nights_charged, total_charges, hold_amount, captured_amount, charged_amount, status)
            VALUES (?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, ?)
            ON CONFLICT (booking_id) DO NOTHING
            """;

    private static final String CHECK_IN = """
            UPDATE folio SET guest_name = ?, status = ? WHERE booking_id = ? AND status = ?
            """;

    private static final String CHECK_OUT = """
            UPDATE folio SET status = ? WHERE booking_id = ? AND status IN (?, ?)
            """;

    private static final String SETTLED_SQL = """
            UPDATE folio SET nights_charged = ?, total_charges = ?, captured_amount = ?, charged_amount = ?, status = ?
             WHERE booking_id = ? AND status = ?
            """;

    private static final String FAILED = """
            UPDATE folio SET captured_amount = ?, status = ? WHERE booking_id = ? AND status = ?
            """;

    private static final String SENT_SQL = "UPDATE folio SET status = ? WHERE booking_id = ? AND status = ?";

    private static final String WITH_STATUS = """
            SELECT booking_id, email, guest_name, room_number, check_in, check_out, nightly_rate, nights_charged,
                   total_charges, hold_amount, captured_amount, charged_amount, status
              FROM folio
             WHERE status = ?
             ORDER BY booking_id
            """;

    private final DataSource dataSource;

    public JdbcFolioRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void open(Folio folio) {
        update(OPEN, "open folio " + folio.bookingId(),
                folio.bookingId(), folio.email(), folio.roomNumber(), folio.checkIn(), folio.checkOut(),
                folio.nightlyRate(), folio.nightsCharged(), folio.totalCharges(), folio.holdAmount(), BOOKED);
    }

    @Override
    public void recordCheckIn(UUID bookingId, String guestName) {
        update(CHECK_IN, "record check-in on folio " + bookingId, guestName, CHECKED_IN, bookingId, BOOKED);
    }

    @Override
    public void recordCheckOut(UUID bookingId) {
        update(CHECK_OUT, "record checkout on folio " + bookingId, CHECKED_OUT, bookingId, BOOKED, CHECKED_IN);
    }

    @Override
    public void recordSettled(UUID bookingId, int nightsCharged, BigDecimal totalCharges,
                              BigDecimal capturedAmount, BigDecimal chargedAmount) {
        update(SETTLED_SQL, "record settlement of folio " + bookingId,
                nightsCharged, totalCharges, capturedAmount, chargedAmount, SETTLED, bookingId, CHECKED_OUT);
    }

    @Override
    public void recordSettlementFailed(UUID bookingId, BigDecimal capturedAmount) {
        update(FAILED, "record failed settlement of folio " + bookingId,
                capturedAmount, SETTLEMENT_FAILED, bookingId, CHECKED_OUT);
    }

    @Override
    public void recordSent(UUID bookingId) {
        update(SENT_SQL, "record folio " + bookingId + " sent", SENT, bookingId, SETTLED);
    }

    @Override
    public List<Folio> withStatus(String status) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(WITH_STATUS)) {
            statement.setString(1, status);
            try (ResultSet rows = statement.executeQuery()) {
                var folios = new ArrayList<Folio>();
                while (rows.next()) {
                    folios.add(new Folio(
                            rows.getObject("booking_id", UUID.class),
                            rows.getString("email"),
                            rows.getString("guest_name"),
                            rows.getInt("room_number"),
                            rows.getObject("check_in", LocalDate.class),
                            rows.getObject("check_out", LocalDate.class),
                            rows.getBigDecimal("nightly_rate"),
                            rows.getInt("nights_charged"),
                            rows.getBigDecimal("total_charges"),
                            rows.getBigDecimal("hold_amount"),
                            rows.getBigDecimal("captured_amount"),
                            rows.getBigDecimal("charged_amount"),
                            rows.getString("status")));
                }
                return folios;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read folios at " + status, e);
        }
    }

    private void update(String sql, String what, Object... parameters) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to " + what, e);
        }
    }
}
