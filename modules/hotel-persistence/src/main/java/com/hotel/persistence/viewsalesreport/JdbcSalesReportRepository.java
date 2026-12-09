package com.hotel.persistence.viewsalesreport;

import com.hotel.core.viewsalesreport.SalesReportRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;

/** Postgres adapter for the Sales Report read model: one entry per settled folio, totalled on read. */
public class JdbcSalesReportRepository implements SalesReportRepository {

    private static final String RECORD = """
            INSERT INTO sales_settlement (booking_id, total_charges) VALUES (?, ?)
            ON CONFLICT (booking_id) DO NOTHING
            """;

    private static final String TOTALS =
            "SELECT COALESCE(SUM(total_charges), 0) AS revenue, COUNT(*) AS settled FROM sales_settlement";

    private final DataSource dataSource;

    public JdbcSalesReportRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void recordSettled(UUID bookingId, BigDecimal totalCharges) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(RECORD)) {
            statement.setObject(1, bookingId);
            statement.setBigDecimal(2, totalCharges);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to record settled folio " + bookingId + " in the sales report", e);
        }
    }

    @Override
    public Totals totals() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(TOTALS);
             ResultSet rows = statement.executeQuery()) {
            rows.next();
            return new Totals(rows.getBigDecimal("revenue"), rows.getInt("settled"));
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to total the sales report", e);
        }
    }
}
