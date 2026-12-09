package com.hotel.core.checkin;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/** The room has been checked out since it was last readied, so it is still being cleaned. */
public class RoomNotReady extends DomainRuleViolatedException {

    public RoomNotReady() {
        super("room-not-ready", "This room is still being cleaned", RuleViolation.DecidedFrom.HISTORY);
    }
}
