package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

public class RoomUnavailable extends DomainRuleViolatedException {

    public RoomUnavailable() {
        super("room-unavailable", "Room is not available for the requested dates", RuleViolation.DecidedFrom.HISTORY);
    }
}
