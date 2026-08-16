package com.hotel.core.room.write.registerroom;

/**
 * The identity of this slice's Dynamic Consistency Boundary.
 *
 * <p>Note what this is <em>not</em>: it is not "the Room aggregate id". This slice does not
 * decide anything about a room's lifecycle — it decides whether a room number is still free.
 * The natural boundary for that question is the room number itself, so that is the entity id.
 *
 * <p>Each write slice is free to pick the boundary its own decision needs. That freedom is
 * the whole point of DCB.
 */
public record RoomNumber(String value) {

    public RoomNumber {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Room number cannot be null or blank");
        }
        value = value.trim();
    }

    @Override
    public String toString() {
        return value;
    }
}
