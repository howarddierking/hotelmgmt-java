-- Read model for the track_folio slice: each booking's account and where settlement stands. The
-- Folio Settler and Folio Mailer read it by status. guest_name, captured_amount and charged_amount
-- are NULL until check-in and settlement record them.

CREATE TABLE IF NOT EXISTS folio
(
    booking_id      UUID           NOT NULL PRIMARY KEY,
    email           VARCHAR(320)   NOT NULL,
    guest_name      VARCHAR(256),
    room_number     INTEGER        NOT NULL,
    check_in        DATE           NOT NULL,
    check_out       DATE           NOT NULL,
    nightly_rate    NUMERIC(12, 2) NOT NULL,
    nights_charged  INTEGER        NOT NULL,
    total_charges   NUMERIC(12, 2) NOT NULL,
    hold_amount     NUMERIC(12, 2) NOT NULL,
    captured_amount NUMERIC(12, 2),
    charged_amount  NUMERIC(12, 2),
    status          VARCHAR(32)    NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_folio_status ON folio (status);
