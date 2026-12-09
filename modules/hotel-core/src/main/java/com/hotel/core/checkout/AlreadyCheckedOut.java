package com.hotel.core.checkout;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The booking has already been checked out. */
public class AlreadyCheckedOut extends DomainRuleViolatedException {

    public AlreadyCheckedOut() {
        super("already-checked-out", "This booking has already been checked out", RuleViolation.DecidedFrom.HISTORY);
    }
}
