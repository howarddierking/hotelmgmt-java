package com.hotel.core.shared;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * The hotel's checkout time, fixed configuration for now, as the model says.
 *
 * <p>Shared because two slices read it and must agree: the Guest Roster's {@code checkOutBy}
 * (10:00 on the checkout date) and the Check-out Automation's deadline, an hour later. An extended
 * checkout for some guests would arrive as a new event on the booking, which both would read.
 */
public final class CheckoutTime {

    /** When a guest is expected to have checked out on their {@code checkOut} date, in the hotel's time zone. */
    public static final LocalTime CHECKOUT_TIME = LocalTime.of(10, 0);

    /** How long after checkout time a guest who has left is checked out for them. */
    public static final Duration GRACE = Duration.ofHours(1);

    /** 10:00 on the checkout date, in the hotel's time zone. */
    public static Instant checkOutBy(LocalDate checkOut, ZoneId hotelZone) {
        return checkOut.atTime(CHECKOUT_TIME).atZone(hotelZone).toInstant();
    }

    /** An hour after {@link #checkOutBy}: when a departed guest is checked out automatically. */
    public static Instant departedDeadline(LocalDate checkOut, ZoneId hotelZone) {
        return checkOutBy(checkOut, hotelZone).plus(GRACE);
    }

    private CheckoutTime() {
    }
}
