package com.hotel.core.readyroom;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

/** A Manager marks a room clean, giving their name as {@code cleanedBy}. */
public record ReadyRoom(int roomNumber, String cleanedBy) {

    public ReadyRoom {
        cleanedBy = Require.text(cleanedBy, "cleanedBy");
    }

    @TargetEntityId
    private RoomToReady targetRoom() {
        return new RoomToReady(roomNumber);
    }
}
