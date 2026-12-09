-- Read model for the view_sales_report slice. The report is one row, but it is stored as one entry
-- per settled folio and totalled on read, so a redelivered Folio Settled can't be counted twice.

CREATE TABLE IF NOT EXISTS sales_settlement
(
    booking_id    UUID           NOT NULL PRIMARY KEY,
    total_charges NUMERIC(12, 2) NOT NULL
);
