package com.hotel.core.trackavailabilityhorizon;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of the Availability Horizon read model.
 *
 * @param seededThrough the last night the room's availability has been seeded through, or
 *                      {@code null} for a room that has been added but never rolled. The model
 *                      says such a room "has no seededThrough yet"; null is that absence, not a
 *                      default standing in for a value.
 */
public record AvailabilityHorizonEntry(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate,
                                       @Nullable LocalDate seededThrough) {

    /** True when the room has never been seeded, or is seeded short of {@code requiredThrough}. */
    public boolean isBehind(LocalDate requiredThrough) {
        return seededThrough == null || seededThrough.isBefore(requiredThrough);
    }
}
