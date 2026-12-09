-- Read model for the track_guest_presence slice: who is staying, and whether they are at the hotel.
-- The Check-out Automation reads it. A checkout removes the booking's row.

CREATE TABLE IF NOT EXISTS guest_roster
(
    booking_id    UUID         NOT NULL PRIMARY KEY,
    email         VARCHAR(320) NOT NULL,
    guest_name    VARCHAR(256) NOT NULL,
    room_number   INTEGER      NOT NULL,
    checked_in_at TIMESTAMPTZ  NOT NULL,
    check_out_by  TIMESTAMPTZ  NOT NULL,
    is_present    BOOLEAN      NOT NULL
);

-- Leaving and arriving are matched by email.
CREATE INDEX IF NOT EXISTS idx_guest_roster_email ON guest_roster (email);
