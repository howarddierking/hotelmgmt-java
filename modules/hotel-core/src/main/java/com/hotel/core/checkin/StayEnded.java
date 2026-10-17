package com.hotel.core.checkin;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** Today is on or after the booking's check-out date. */
public class StayEnded extends DomainRuleViolatedException {

    public StayEnded() {
        super("stay-ended", "This stay has already ended", RuleViolation.DecidedFrom.HISTORY);
    }
}
