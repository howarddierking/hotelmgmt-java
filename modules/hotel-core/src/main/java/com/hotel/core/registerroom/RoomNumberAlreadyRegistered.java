package com.hotel.core.registerroom;

import com.hotel.core.shared.DomainRuleViolatedException;

public class RoomNumberAlreadyRegistered extends DomainRuleViolatedException {

    public RoomNumberAlreadyRegistered(String roomNumber) {
        super("room.number-already-registered",
              "Room number '" + roomNumber + "' is already registered");
    }
}
