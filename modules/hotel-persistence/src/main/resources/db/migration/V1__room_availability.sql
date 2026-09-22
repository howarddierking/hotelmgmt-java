-- Read model for the view_room_availability slice: one row per room per night.
--
-- Read-model tables are disposable. This one is derived state, rebuilt by replaying the event
-- store, which is why it carries no foreign keys and no business constraints beyond what the
-- query needs — the events are the source of truth, not this table.
--
-- The primary key is load-bearing rather than hygienic. The query counts a room's available
-- nights and compares that count to the nights requested, so a room with two rows for one night
-- would be offered a stay it cannot honour. It is also what makes the projection's seed
-- idempotent: ON CONFLICT DO NOTHING needs this key to conflict on.
--
-- Axon's tracking-token table is deliberately NOT defined here. Axon owns that schema and creates
-- it itself at startup (see PersistenceConfiguration), so the DDL can never drift from the SQL
-- the framework issues against it.

CREATE TABLE IF NOT EXISTS room_availability
(
    room_number  INTEGER     NOT NULL,
    night        DATE        NOT NULL,
    room_type    VARCHAR(64) NOT NULL,
    capacity     INTEGER     NOT NULL,
    is_available BOOLEAN     NOT NULL,
    PRIMARY KEY (room_number, night)
);

-- The search predicate, leading on the night range because every search is bounded by dates and
-- only some are narrowed by type.
CREATE INDEX IF NOT EXISTS idx_room_availability_search
    ON room_availability (night, room_type, capacity);
