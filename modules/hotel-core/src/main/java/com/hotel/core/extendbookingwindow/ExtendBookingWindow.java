package com.hotel.core.extendbookingwindow;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** Extend the booking window for the week starting {@code weekOf}, which is always a Monday. */
public record ExtendBookingWindow(LocalDate weekOf) {

    public ExtendBookingWindow {
        weekOf = Require.present(weekOf, "weekOf");
        if (weekOf.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("weekOf must be a Monday, was " + weekOf);
        }
    }

    @TargetEntityId
    private WeekOf targetWeek() {
        return new WeekOf(weekOf);
    }
}
