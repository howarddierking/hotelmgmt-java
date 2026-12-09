package com.hotel.core.trackguestpresence;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The port, held in a map: what a test needs, and the contract the Postgres adapter must keep. */
public final class InMemoryGuestRosterRepository implements GuestRosterRepository {

    private final Map<UUID, GuestRosterEntry> rows = new ConcurrentHashMap<>();

    @Override
    public void add(GuestRosterEntry entry) {
        rows.putIfAbsent(entry.bookingId(), entry);
    }

    @Override
    public void markPresence(String email, boolean isPresent) {
        rows.replaceAll((id, row) -> row.email().equals(email)
                ? new GuestRosterEntry(row.bookingId(), row.email(), row.guestName(), row.roomNumber(),
                        row.checkedInAt(), row.checkOutBy(), isPresent)
                : row);
    }

    @Override
    public void remove(UUID bookingId) {
        rows.remove(bookingId);
    }

    @Override
    public List<GuestRosterEntry> all() {
        return rows.values().stream().sorted(Comparator.comparing(GuestRosterEntry::roomNumber)).toList();
    }
}
