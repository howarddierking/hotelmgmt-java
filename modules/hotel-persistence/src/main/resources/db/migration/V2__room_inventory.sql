-- Read model for the view_room_inventory slice: one row per room that has been added.
--
-- Derived state, rebuilt by replaying the event store, like room_availability: no foreign keys and
-- no constraints beyond the key. The key is what makes the projection idempotent, since
-- ON CONFLICT DO NOTHING needs it to conflict on.

CREATE TABLE IF NOT EXISTS room_inventory
(
    room_number INTEGER     NOT NULL PRIMARY KEY,
    floor       INTEGER     NOT NULL,
    room_type   VARCHAR(64) NOT NULL,
    capacity    INTEGER     NOT NULL
);
