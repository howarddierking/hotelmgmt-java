package com.hotel.core.addroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

public class RoomAlreadyExists extends DomainRuleViolatedException {

    public RoomAlreadyExists() {
        super("room-already-exists", "A room with that number already exists", RuleViolation.DecidedFrom.HISTORY);
    }
}
