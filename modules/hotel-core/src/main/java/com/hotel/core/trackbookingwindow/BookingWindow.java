package com.hotel.core.trackbookingwindow;

import java.time.LocalDate;

/** The Booking Window read model: the latest week extended, and how far it reaches. */
public record BookingWindow(LocalDate weekOf, LocalDate requiredThrough) {
}
