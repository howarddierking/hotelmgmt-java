package com.hotel.core.checkin;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The booking has already been checked in. */
public class AlreadyCheckedIn extends DomainRuleViolatedException {

    public AlreadyCheckedIn() {
        super("already-checked-in", "This booking has already been checked in", RuleViolation.DecidedFrom.HISTORY);
    }
}
