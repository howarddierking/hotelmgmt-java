package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The stay's check-in is before today, in the hotel's time zone. Past nights are never bookable. */
public class StayInPast extends DomainRuleViolatedException {

    public StayInPast() {
        super("stay-in-past", "Past nights can't be booked", RuleViolation.DecidedFrom.REQUEST);
    }
}
