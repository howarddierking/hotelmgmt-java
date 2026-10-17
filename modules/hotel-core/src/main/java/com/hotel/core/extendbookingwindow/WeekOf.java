package com.hotel.core.extendbookingwindow;

import java.time.LocalDate;

/** The boundary's identity: one week, named by its Monday. */
record WeekOf(LocalDate value) {

    @Override
    public String toString() {
        return value.toString();
    }
}
