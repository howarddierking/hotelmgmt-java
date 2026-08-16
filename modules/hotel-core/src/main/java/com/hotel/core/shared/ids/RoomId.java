package com.hotel.core.shared.ids;

import java.util.UUID;

/**
 * Identity of a physical room.
 *
 * <p>Identifiers are type-prefixed ({@code Room:<uuid>}) so that a value read out of the
 * event store, a log line or a tag is self-describing, and so that two different id types
 * can never collide in the tag index.
 */
public record RoomId(String raw) {

    private static final String ENTITY_TYPE = "Room";

    public RoomId {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Room ID cannot be null or blank");
        }
        raw = raw.startsWith(ENTITY_TYPE + ":") ? raw : ENTITY_TYPE + ":" + raw;
    }

    public static RoomId of(String raw) {
        return new RoomId(raw);
    }

    public static RoomId random() {
        return new RoomId(UUID.randomUUID().toString());
    }

    @Override
    public String toString() {
        return raw;
    }
}
