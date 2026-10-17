package com.hotel.core.shared;

/**
 * The room was never added. Shared because the model gives Book Room and Roll Availability the same
 * code, {@code room-not-found}.
 */
public class RoomNotFound extends DomainRuleViolatedException {

    public RoomNotFound() {
        super("room-not-found", "No room with that number exists", RuleViolation.DecidedFrom.HISTORY);
    }
}
