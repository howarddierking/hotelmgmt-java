package com.hotel.core.addroom;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.math.BigDecimal;

/**
 * Add a physical room to the hotel's inventory.
 *
 * <p>{@link TargetEntityId} is derived rather than carried as a field: the caller thinks in terms
 * of "a room with this number", not in terms of the boundary the decision needs.
 *
 * <p>The numeric fields are primitives, which satisfies INV-2 structurally — there is no null to
 * guard against. The model states no range for them, so none is invented here (TR-1); a
 * malformed request is rejected at the edge in {@code RoomRoutes}.
 */
public record AddRoom(int roomNumber, int floor, String roomType, int capacity, BigDecimal nightlyRate) {

    public AddRoom {
        roomType = Require.text(roomType, "roomType");
        nightlyRate = Require.present(nightlyRate, "nightlyRate");
    }

    @TargetEntityId
    private RoomNumber targetRoomNumber() {
        return new RoomNumber(roomNumber);
    }
}
