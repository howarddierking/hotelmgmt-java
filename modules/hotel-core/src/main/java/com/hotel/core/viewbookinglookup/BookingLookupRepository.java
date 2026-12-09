package com.hotel.core.viewbookinglookup;

import java.util.OptionalInt;
import java.util.UUID;

/**
 * Port for the Booking Lookup read model: each booking's room. Writes are idempotent by contract,
 * because a streaming processor delivers at least once.
 */
public interface BookingLookupRepository {

    /** Records the booking's room unless the booking already has a row. */
    void add(UUID bookingId, int roomNumber);

    /** The booking's room, or empty for a booking the lookup has no row for. */
    OptionalInt roomOf(UUID bookingId);
}
