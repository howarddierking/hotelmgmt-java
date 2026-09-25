package com.hotel.core.shared;

/**
 * The one room type value the model reserves.
 *
 * <p>The Booking Screen's {@code roomType} is a room type or {@code Any}, where {@code Any} is an
 * explicit choice meaning rooms of any type. Because the two share a field, {@code Add Room} refuses
 * a room whose type reads the same, compared without regard to case — so a search for {@code Any}
 * can never be mistaken for a search for one particular room type.
 */
public final class RoomTypes {

    public static final String ANY = "Any";

    private RoomTypes() {}

    public static boolean isAny(String roomType) {
        return ANY.equalsIgnoreCase(roomType.trim());
    }
}
