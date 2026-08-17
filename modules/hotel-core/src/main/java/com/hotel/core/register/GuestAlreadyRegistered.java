package com.hotel.core.register;

import com.hotel.core.shared.DomainRuleViolatedException;

public class GuestAlreadyRegistered extends DomainRuleViolatedException {

    public GuestAlreadyRegistered() {
        super("guest.already-registered", "A guest cannot be registered more than once");
    }
}
