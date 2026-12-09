package com.hotel.core.shared;

/** The booking was never checked in. Shared because the model gives Check Out and Check Out Departed Guest the same code. */
public class NotCheckedIn extends DomainRuleViolatedException {

    public NotCheckedIn() {
        super("not-checked-in", "This booking has not been checked in", RuleViolation.DecidedFrom.HISTORY);
    }
}
