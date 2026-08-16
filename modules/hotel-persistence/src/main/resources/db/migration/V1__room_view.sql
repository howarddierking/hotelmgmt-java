-- Read model for the "rooms" capability.
--
-- Read-model tables are disposable: they are derived state, rebuilt by replaying the event
-- store. That is why they carry no foreign keys to each other and no business constraints
-- beyond what a query needs — the events are the source of truth, not this table.
--
-- Axon's tracking-token table is deliberately NOT defined here. Axon owns that schema and
-- creates it itself at startup (see PersistenceConfiguration), so the DDL can never drift
-- from the SQL the framework issues against it.

CREATE TABLE IF NOT EXISTS room_view
(
    room_id     VARCHAR(255) PRIMARY KEY,
    room_number VARCHAR(32)  NOT NULL,
    room_type   VARCHAR(32)  NOT NULL,
    capacity    INTEGER      NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_room_view_room_number ON room_view (room_number);
