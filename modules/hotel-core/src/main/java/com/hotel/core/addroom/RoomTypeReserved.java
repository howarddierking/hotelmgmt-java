package com.hotel.core.addroom;

import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.RoomTypes;
import com.hotel.core.shared.RuleViolation;

/** A room may not be given the type the Booking Screen uses to mean any type. See {@link RoomTypes}. */
public class RoomTypeReserved extends DomainRuleViolatedException {

    public RoomTypeReserved() {
        super("room-type-reserved", "Any is reserved and cannot be a room type", RuleViolation.DecidedFrom.REQUEST);
    }
}
