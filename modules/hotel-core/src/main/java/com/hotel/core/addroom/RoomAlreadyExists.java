package com.hotel.core.addroom;

import com.hotel.core.shared.DomainRuleViolatedException;

public class RoomAlreadyExists extends DomainRuleViolatedException {

    public RoomAlreadyExists() {
        super("room.already-exists", "A room with that number already exists");
    }
}
