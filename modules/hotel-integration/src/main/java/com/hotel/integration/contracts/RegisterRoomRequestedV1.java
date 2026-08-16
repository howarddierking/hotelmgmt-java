package com.hotel.integration.contracts;

/**
 * Inbound contract consumed from {@link IntegrationTopics#ROOM_REGISTRATIONS_INBOUND}.
 *
 * <p>An upstream system asking this hotel to register a room. Note that it is a
 * <em>request</em>, not a fact: the hotel remains free to reject it. Inbound integration
 * messages become commands, never events.
 */
public record RegisterRoomRequestedV1(
        String roomNumber,
        String roomType,
        int capacity
) {
}
