package com.hotel.integration.contracts;

/**
 * The topics this application publishes to and consumes from.
 *
 * <p>The {@code .v1} suffix is the contract version. A breaking change to a payload means a
 * new topic, published alongside the old one until consumers have migrated — never an
 * in-place change to a topic other systems already read.
 */
public final class IntegrationTopics {

    /** Outbound: facts about this hotel's room inventory, for anyone who cares. */
    public static final String ROOMS_OUTBOUND = "hotel.rooms.v1";

    /** Inbound: room registrations pushed by an upstream property-management system. */
    public static final String ROOM_REGISTRATIONS_INBOUND = "pms.room-registrations.v1";

    private IntegrationTopics() {
    }
}
