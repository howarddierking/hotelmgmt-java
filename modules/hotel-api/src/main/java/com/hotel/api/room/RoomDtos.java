package com.hotel.api.room;

import com.hotel.core.viewroomavailability.AvailableRoom;
import com.hotel.core.viewroominventory.RoomInventoryEntry;

import java.math.BigDecimal;
import java.util.List;

/**
 * The HTTP wire contract for room inventory and availability.
 *
 * <p>The numeric fields are boxed deliberately. The domain command takes primitives — INV-2 is
 * satisfied structurally there — but a missing JSON field would deserialise to {@code 0} on a
 * primitive and slip through as a real room number. Boxing lets the edge tell "absent" from
 * "zero" and return a 400 that says so.
 *
 * <p>These are separate types from the domain's commands, queries and read models even where the
 * fields currently match: the wire contract and the model have to be free to change at different
 * speeds.
 */
final class RoomDtos {

    record AddRoomRequest(Integer roomNumber, Integer floor, String roomType, Integer capacity, BigDecimal nightlyRate) {
    }

    /**
     * Echoes the room number, which is the room's identity — the model gives rooms no surrogate
     * id, so there is nothing else to return that the domain could honour.
     */
    record AddRoomResponse(int roomNumber) {
    }

    /**
     * The Booking Screen's answer.
     *
     * <p>Wrapped in an object rather than returned as a bare array so the response can gain a
     * field — a horizon, a count, a next page — without breaking every client.
     */
    record AvailabilityResponse(List<AvailableRoomEntry> rooms) {

        static AvailabilityResponse from(List<AvailableRoom> rooms) {
            return new AvailabilityResponse(rooms.stream()
                    .map(room -> new AvailableRoomEntry(
                            room.roomNumber(), room.roomType(), room.capacity(), room.nightlyRate()))
                    .toList());
        }
    }

    record AvailableRoomEntry(int roomNumber, String roomType, int capacity, BigDecimal nightlyRate) {
    }

    /** The Room Management screen's inventory, wrapped for the same reason as the availability answer. */
    record RoomInventoryResponse(List<RoomInventoryItem> rooms) {

        static RoomInventoryResponse from(List<RoomInventoryEntry> rooms) {
            return new RoomInventoryResponse(rooms.stream()
                    .map(room -> new RoomInventoryItem(
                            room.roomNumber(), room.floor(), room.roomType(), room.capacity(), room.nightlyRate()))
                    .toList());
        }
    }

    record RoomInventoryItem(int roomNumber, int floor, String roomType, int capacity, BigDecimal nightlyRate) {
    }

    private RoomDtos() {
    }
}
