package com.hotel.core.addroom;

/**
 * The identity of this slice's Dynamic Consistency Boundary.
 *
 * <p>The model gives a room no surrogate id: the room number <em>is</em> the identity. So the
 * boundary this slice draws — "is this number still free?" — is keyed on the number itself.
 */
public record RoomNumber(int value) {

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
