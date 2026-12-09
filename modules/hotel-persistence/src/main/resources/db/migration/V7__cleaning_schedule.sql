-- Read model for the view_cleaning_schedule slice: one cleaning job per booking, for its room on the
-- guest's checkout date. Status is the model's own words: Scheduled, Needs cleaning, Clean.

CREATE TABLE IF NOT EXISTS cleaning_schedule
(
    booking_id      UUID        NOT NULL PRIMARY KEY,
    room_number     INTEGER     NOT NULL,
    guest_check_out DATE        NOT NULL,
    cleaning_status VARCHAR(32) NOT NULL
);

-- Room Readied cleans a room's jobs that need cleaning.
CREATE INDEX IF NOT EXISTS idx_cleaning_schedule_room ON cleaning_schedule (room_number, cleaning_status);
