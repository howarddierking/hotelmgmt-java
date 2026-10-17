package com.hotel.core.checkin;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** Today is before the booking's check-in date. */
public class TooEarlyToCheckIn extends DomainRuleViolatedException {

    public TooEarlyToCheckIn() {
        super("too-early-to-check-in", "Check-in opens on the first day of the stay", RuleViolation.DecidedFrom.HISTORY);
    }
}
