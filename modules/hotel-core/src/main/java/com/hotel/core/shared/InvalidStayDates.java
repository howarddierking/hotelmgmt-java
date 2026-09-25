package com.hotel.core.shared;

/**
 * A stay is at least one night: {@code checkOut} must be after {@code checkIn}.
 *
 * <p>Shared because the model gives the Booking Screen's search and the {@code Book Room} command the
 * same code, so that a direct call cannot book what the screen would refuse.
 */
public class InvalidStayDates extends DomainRuleViolatedException {

    public InvalidStayDates() {
        super("invalid-stay-dates", "Check-out must be after check-in", RuleViolation.DecidedFrom.REQUEST);
    }
}
