-- Read model for the track_booking_window slice: the current booking window, a single row.
--
-- The single-row key (id is always TRUE) is what lets the projection upsert one value rather than
-- accumulate a row per week. Derived state, rebuilt by replay, like the other read models.

CREATE TABLE IF NOT EXISTS booking_window
(
    id               BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (id),
    week_of          DATE    NOT NULL,
    required_through DATE    NOT NULL
);
