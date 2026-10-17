package com.hotel.core.trackbookingwindow;

import org.jspecify.annotations.Nullable;

import java.util.Optional;

/** Test double for the port, honouring the same "never backwards" contract as the adapter. */
public class InMemoryBookingWindowRepository implements BookingWindowRepository {

    private @Nullable BookingWindow current;

    @Override
    public Optional<BookingWindow> current() {
        return Optional.ofNullable(current);
    }

    @Override
    public void advanceTo(BookingWindow window) {
        if (current == null || window.weekOf().isAfter(current.weekOf())) {
            current = window;
        }
    }
}
