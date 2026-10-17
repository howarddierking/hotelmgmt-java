package com.hotel.core.checkin;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** A booking id that does not exist, or an email that is not the booking's. One answer for both, so nobody learns a booking exists without knowing its email. */
public class BookingNotFound extends DomainRuleViolatedException {

    public BookingNotFound() {
        super("booking-not-found", "No booking matches that id and email", RuleViolation.DecidedFrom.HISTORY);
    }
}
