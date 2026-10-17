package com.hotel.core.rollavailability;

/** The boundary's identity: one room. */
record RollTarget(int roomNumber) {

    @Override
    public String toString() {
        return String.valueOf(roomNumber);
    }
}
