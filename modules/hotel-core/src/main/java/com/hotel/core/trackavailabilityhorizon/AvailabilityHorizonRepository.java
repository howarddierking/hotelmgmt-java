package com.hotel.core.trackavailabilityhorizon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Port for the Availability Horizon read model. Writes are idempotent by contract, because a
 * streaming processor delivers at least once.
 *
 * <p>Read directly by the Availability Maintainer in {@code roll_availability}: the model draws the
 * read model into the automation, and this port is that edge.
 */
public interface AvailabilityHorizonRepository {

    /** Adds the room's row, not yet seeded, unless it already has one. */
    void addRoom(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate);

    /** Sets the room's seededThrough to {@code throughNight} if that is later than the current value. */
    void recordSeededThrough(int roomNumber, LocalDate throughNight);

    /** Every room, in room-number order. */
    List<AvailabilityHorizonEntry> all();
}
