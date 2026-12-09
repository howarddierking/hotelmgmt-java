package com.hotel.core.settlefolio;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The booking hasn't been checked out, so there is nothing to settle yet. */
public class NotCheckedOut extends DomainRuleViolatedException {

    public NotCheckedOut() {
        super("not-checked-out", "This booking has not been checked out", RuleViolation.DecidedFrom.HISTORY);
    }
}
