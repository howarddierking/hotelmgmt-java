package com.hotel.core.viewroomavailability;

import com.hotel.core.shared.Require;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * The Booking Screen's question: which rooms can I have, for these dates, of this type and size?
 *
 * <p>A query is not a command, so INV-2 does not reach it — but the same reasoning does, and the
 * guards are here for the same reason they are on a command: an under-populated search is not a
 * search, and a caller on some other transport must not be able to build one.
 *
 * <p><strong>{@code roomType} is nullable, and the model does not say it may be.</strong> The
 * Booking Screen declares the field, and TR-5 makes the declaration the shape, so a faithful
 * transcription would require it. Treating blank as "any type" is a deliberate extension, taken
 * knowingly, and is raised against the model rather than settled here (TR-1).
 *
 * <p>The zero-night case is a real gap in the model, guarded here rather than resolved: with the
 * qualifying rule stated as a count, {@code checkIn == checkOut} asks for zero nights, every room
 * has zero available nights in an empty range, and every room in the hotel would match. That is an
 * {@link IllegalArgumentException} — a programming error, a 400 at the edge — never a refused
 * business rule.
 */
public record FindAvailableRooms(
        @Nullable String roomType,
        int capacity,
        LocalDate checkIn,
        LocalDate checkOut
) {

    public FindAvailableRooms {
        checkIn = Require.present(checkIn, "checkIn");
        checkOut = Require.present(checkOut, "checkOut");
        if (!checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("checkOut must be after checkIn");
        }
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        roomType = (roomType == null || roomType.isBlank()) ? null : roomType.trim();
    }

    /** Nights in {@code [checkIn, checkOut)} — the number a room has to satisfy in full. */
    public int nightsRequested() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    /** Empty when nothing satisfies the whole stay. The screen says so rather than showing a partial list. */
    public record Result(List<AvailableRoom> rooms) {
    }
}
