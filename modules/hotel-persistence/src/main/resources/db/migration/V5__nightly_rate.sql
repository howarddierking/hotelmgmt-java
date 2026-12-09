-- Rooms now carry a nightly rate (add_room), which rides along on the inventory, the availability
-- horizon and every night of room availability, so the Booking Screen can show the price.
--
-- NOT NULL with no default, deliberately: the events written before the rate existed have no true
-- rate, so these tables must be rebuilt from an event store that has one. On a table that still
-- holds rows this migration fails, which is the point.
--
-- held_by is storage bookkeeping, not part of the model's row: the booking that holds a night. It
-- is what lets an early checkout free only its own nights, so a redelivered Checked Out never hands
-- back a night a later booking took.

ALTER TABLE room_inventory       ADD COLUMN nightly_rate NUMERIC(12, 2) NOT NULL;
ALTER TABLE availability_horizon ADD COLUMN nightly_rate NUMERIC(12, 2) NOT NULL;
ALTER TABLE room_availability    ADD COLUMN nightly_rate NUMERIC(12, 2) NOT NULL;
ALTER TABLE room_availability    ADD COLUMN held_by      UUID;
