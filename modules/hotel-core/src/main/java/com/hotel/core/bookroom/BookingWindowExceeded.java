package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The stay's check-out is more than 180 days after today: the hotel takes bookings up to six months out. */
public class BookingWindowExceeded extends DomainRuleViolatedException {

    public BookingWindowExceeded() {
        super("booking-window-exceeded", "Bookings can be made up to 180 days ahead", RuleViolation.DecidedFrom.REQUEST);
    }
}
