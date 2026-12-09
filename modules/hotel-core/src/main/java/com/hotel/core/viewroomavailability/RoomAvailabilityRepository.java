package com.hotel.core.viewroomavailability;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Port. The domain states what it needs from storage; it does not state how.
 *
 * <p>The Postgres adapter lives in {@code hotel-persistence} and is bound to this interface by the
 * composition root. Tests bind an in-memory one, which is why this slice's tests need no database.
 *
 * <p><strong>Every write here is idempotent by contract, not by accident.</strong> A streaming
 * processor delivers at-least-once and a replay re-applies the entire history, so each method
 * below is specified so that applying it twice is indistinguishable from applying it once. The
 * seed in particular <em>never overwrites</em>: re-seeding a night that a booking has already
 * taken must not hand the room back out.
 */
public interface RoomAvailabilityRepository {

    /**
     * Adds a row for each night that has none, and leaves every existing row exactly as it is.
     *
     * <p>Insert-if-absent rather than upsert, deliberately. A roll and a booking touch the same
     * rows, and the roll is the older fact — so on redelivery or replay the roll must yield to
     * whatever the booking already recorded, not overwrite it back to available.
     */
    void seedNights(List<RoomAvailability> nights);

    /** Removes every row for this room on a night before {@code night}. Nights that fell into the past. */
    void removeNightsBefore(int roomNumber, LocalDate night);

    /**
     * Marks the given nights of one room unavailable, held by {@code bookingId}, ignoring nights
     * that have no row.
     *
     * <p>Ignoring rather than inserting is forced by the model: {@code Room Booked} carries no
     * {@code roomType} or {@code capacity}, so there is nothing to build a complete row out of. A
     * booking outside the seeded window therefore records nothing here — and needs to record
     * nothing, because a query over unseeded nights already matches no room (INV-9).
     *
     * <p>The holder is not part of the model's row. It is storage bookkeeping that makes
     * {@link #markAvailable} safe to redeliver.
     */
    void markUnavailable(int roomNumber, List<LocalDate> nights, UUID bookingId);

    /**
     * Marks available those of the given nights that {@code bookingId} holds, ignoring every other
     * night, held or not.
     *
     * <p>Only the holder's nights: a night an early checkout freed may since have been booked by
     * someone else, and a redelivered checkout must not hand it back out.
     */
    void markAvailable(int roomNumber, List<LocalDate> nights, UUID bookingId);

    /**
     * Every row in the half-open night range {@code [fromNight, untilNight)} for rooms that can
     * seat {@code minimumCapacity}, optionally narrowed to one {@code roomType}.
     *
     * <p>Both adapters must read this the same way: {@code capacity >= minimumCapacity} — a bigger
     * room can seat a smaller party — and {@code roomType} equal when given, unfiltered when
     * {@code null}. Rows are returned whether available or not; deciding what the counts
     * <em>mean</em> is the query handler's job and stays in the domain.
     */
    List<RoomAvailability> nightsIn(
            LocalDate fromNight,
            LocalDate untilNight,
            @Nullable String roomType,
            int minimumCapacity);
}
