package com.hotel.core.viewroomavailability;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Test double for the read-model port. Its existence is the payoff of declaring the port in the
 * domain: this slice is tested without Postgres, Docker or Flyway.
 *
 * <p>It is keyed by {@code (roomNumber, night)} because the real table is, and the query handler's
 * count rule is only correct if a room cannot have two rows for one night. A double that let
 * duplicates in would make the counting test pass for the wrong reason.
 *
 * <p>Every method here has a one-to-one counterpart in {@code JdbcRoomAvailabilityRepository}, and
 * the port's javadoc — not this class — is the contract both implement.
 */
class InMemoryRoomAvailabilityRepository implements RoomAvailabilityRepository {

    private record Key(int roomNumber, LocalDate night) {
    }

    private final Map<Key, RoomAvailability> rows = new ConcurrentHashMap<>();
    /** Which booking holds each unavailable night: the adapter's bookkeeping, not the model's row. */
    private final Map<Key, UUID> holders = new ConcurrentHashMap<>();

    @Override
    public void seedNights(List<RoomAvailability> nights) {
        // putIfAbsent, not put: a re-seed must never overwrite what a booking already recorded.
        nights.forEach(night -> rows.putIfAbsent(new Key(night.roomNumber(), night.night()), night));
    }

    @Override
    public void removeNightsBefore(int roomNumber, LocalDate night) {
        rows.keySet().removeIf(key -> key.roomNumber() == roomNumber && key.night().isBefore(night));
        holders.keySet().removeIf(key -> key.roomNumber() == roomNumber && key.night().isBefore(night));
    }

    @Override
    public void markUnavailable(int roomNumber, List<LocalDate> nights, UUID bookingId) {
        nights.forEach(night -> {
            var key = new Key(roomNumber, night);
            if (rows.computeIfPresent(key, (k, row) -> withAvailability(row, false)) != null) {
                holders.put(key, bookingId);
            }
        });
    }

    @Override
    public void markAvailable(int roomNumber, List<LocalDate> nights, UUID bookingId) {
        nights.forEach(night -> {
            var key = new Key(roomNumber, night);
            if (holders.remove(key, bookingId)) {
                rows.computeIfPresent(key, (k, row) -> withAvailability(row, true));
            }
        });
    }

    private static RoomAvailability withAvailability(RoomAvailability row, boolean available) {
        return new RoomAvailability(row.roomNumber(), row.night(), row.roomType(), row.capacity(),
                row.nightlyRate(), available);
    }

    @Override
    public List<RoomAvailability> nightsIn(
            LocalDate fromNight,
            LocalDate untilNight,
            @Nullable String roomType,
            int minimumCapacity
    ) {
        return rows.values().stream()
                .filter(row -> !row.night().isBefore(fromNight) && row.night().isBefore(untilNight))
                .filter(row -> roomType == null || roomType.equals(row.roomType()))
                .filter(row -> row.capacity() >= minimumCapacity)
                .sorted(Comparator.comparingInt(RoomAvailability::roomNumber)
                                  .thenComparing(RoomAvailability::night))
                .toList();
    }

    /** Test-only. Lets a test assert on a read-model row the way the model's {@code then} blocks do. */
    Optional<RoomAvailability> find(int roomNumber, LocalDate night) {
        return Optional.ofNullable(rows.get(new Key(roomNumber, night)));
    }

    /** Test-only. Every row, for asserting that a trim actually removed something. */
    List<RoomAvailability> all() {
        return rows.values().stream()
                   .sorted(Comparator.comparingInt(RoomAvailability::roomNumber)
                                     .thenComparing(RoomAvailability::night))
                   .toList();
    }
}
