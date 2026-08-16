package com.hotel.integration.contracts;

/**
 * Outbound contract published to {@link IntegrationTopics#ROOMS_OUTBOUND}.
 *
 * <p>This is deliberately a <em>separate type</em> from the internal
 * {@code com.hotel.core.room.events.RoomRegistered}, even though the two currently carry the
 * same fields. Internal events are free to change as the model is refined; this record is a
 * published contract other systems depend on. Publishing the domain event directly would
 * couple every consumer to the domain model and make the model unchangeable in practice.
 *
 * @param eventType constant discriminator so consumers can route without inspecting headers
 */
public record RoomRegisteredV1(
        String eventType,
        String roomId,
        String roomNumber,
        String roomType,
        int capacity
) {

    public static final String TYPE = "RoomRegistered";

    public RoomRegisteredV1(String roomId, String roomNumber, String roomType, int capacity) {
        this(TYPE, roomId, roomNumber, roomType, capacity);
    }
}
