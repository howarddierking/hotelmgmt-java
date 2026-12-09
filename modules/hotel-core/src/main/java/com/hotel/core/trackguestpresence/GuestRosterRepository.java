package com.hotel.core.trackguestpresence;

import java.util.List;
import java.util.UUID;

/**
 * Port for the Guest Roster read model. Writes are idempotent by contract.
 *
 * <p>Read directly by the Check-out Automation in {@code check_out_automation}: the model draws the
 * read model into the automation, and this port is that edge.
 */
public interface GuestRosterRepository {

    /** Adds the booking's row unless it already has one. */
    void add(GuestRosterEntry entry);

    /** Sets whether the guest is at the hotel on every row with this email. */
    void markPresence(String email, boolean isPresent);

    /** Removes the booking's row, if there is one. */
    void remove(UUID bookingId);

    /** Every row, by {@code checkOutBy}. */
    List<GuestRosterEntry> all();
}
