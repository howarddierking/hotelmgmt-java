-- Read model for the track_availability_horizon slice: each room, and the last night its
-- availability has been seeded through. seeded_through is NULL for a room added but never rolled.

CREATE TABLE IF NOT EXISTS availability_horizon
(
    room_number    INTEGER     NOT NULL PRIMARY KEY,
    room_type      VARCHAR(64) NOT NULL,
    capacity       INTEGER     NOT NULL,
    seeded_through DATE
);
