package com.hotel.core.readyroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

/**
 * The room has nothing to clean: never checked out, or not checked out since it was last readied.
 * This stops a readying that comes before the checkout it was meant to follow.
 */
public class RoomAlreadyClean extends DomainRuleViolatedException {

    public RoomAlreadyClean() {
        super("room-already-clean", "This room has nothing to clean", RuleViolation.DecidedFrom.HISTORY);
    }
}
