package com.hotel.core.rollavailability;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.time.LocalDate;

/** Seed a room's availability across {@code [fromNight, throughNight]}, trimming the nights before. */
public record RollAvailability(int roomNumber, String roomType, int capacity, LocalDate fromNight, LocalDate throughNight) {

    public RollAvailability {
        roomType = Require.text(roomType, "roomType");
        fromNight = Require.present(fromNight, "fromNight");
        throughNight = Require.present(throughNight, "throughNight");
    }

    @TargetEntityId
    private RollTarget targetRoom() {
        return new RollTarget(roomNumber);
    }
}
