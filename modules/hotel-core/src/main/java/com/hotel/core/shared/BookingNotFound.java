package com.hotel.core.shared;

/**
 * A booking id that does not exist, or an email (or room) that is not the booking's. One answer for
 * all of them, so nobody learns a booking exists without knowing its email. Shared because the model
 * gives Check-in and Check Out the same code.
 */
public class BookingNotFound extends DomainRuleViolatedException {

    public BookingNotFound() {
        super("booking-not-found", "No booking matches that id and email", RuleViolation.DecidedFrom.HISTORY);
    }
}
