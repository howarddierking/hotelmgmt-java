package com.hotel.core.bookroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RuleViolation;

public class GuestNotRegistered extends DomainRuleViolatedException {

    public GuestNotRegistered() {
        super("guest-not-registered", "No guest is registered with that email", RuleViolation.DecidedFrom.HISTORY);
    }
}
