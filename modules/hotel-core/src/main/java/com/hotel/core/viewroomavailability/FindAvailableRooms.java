package com.hotel.core.viewroomavailability;

import com.hotel.core.shared.Require;
import com.hotel.core.shared.RoomTypes;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * The Booking Screen's question: which rooms can I have, for these dates, of this type and size?
 *
 * <p>A query is not a command, so INV-2 does not reach it — but the same reasoning does, and the
 * guards are here for the same reason they are on a command: an under-populated search is not a
 * search, and a caller on some other transport must not be able to build one. {@code roomType} is
 * one of those fields. It is a room type or {@link RoomTypes#ANY}, never blank: a blank value does
 * not mean Any, and there is no default.
 *
 * <p>Dates in the wrong order are different. A search whose {@code checkOut} is on or before its
 * {@code checkIn} is fully populated, and the model refuses it by name — {@code invalid-stay-dates}
 * — so it is refused by the query handler as a rule (INV-5), not rejected here as malformed.
 */
public record FindAvailableRooms(
        String roomType,
        int capacity,
        LocalDate checkIn,
        LocalDate checkOut
) {

    public FindAvailableRooms {
        roomType = Require.text(roomType, "roomType");
        checkIn = Require.present(checkIn, "checkIn");
        checkOut = Require.present(checkOut, "checkOut");
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
    }

    /** True when the Guest chose Any rather than naming a type. */
    public boolean anyRoomType() {
        return RoomTypes.isAny(roomType);
    }

    /** Nights in {@code [checkIn, checkOut)} — the number a room has to satisfy in full. */
    public int nightsRequested() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    /** Empty when nothing satisfies the whole stay. The screen says so rather than showing a partial list. */
    public record Result(List<AvailableRoom> rooms) {
    }
}
