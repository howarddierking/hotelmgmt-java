package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

public class RoomNotFound extends DomainRuleViolatedException {

    public RoomNotFound() {
        super("room-not-found", "No room with that number exists", RuleViolation.DecidedFrom.HISTORY);
    }
}
