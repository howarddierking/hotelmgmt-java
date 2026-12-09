-- Read model for the view_booking_lookup slice: each booking's room. Derived state, rebuilt by replay.

CREATE TABLE IF NOT EXISTS booking_lookup
(
    booking_id  UUID    NOT NULL PRIMARY KEY,
    room_number INTEGER NOT NULL
);
