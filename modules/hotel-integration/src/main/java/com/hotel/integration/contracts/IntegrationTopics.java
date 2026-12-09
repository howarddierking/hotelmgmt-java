package com.hotel.integration.contracts;

/**
 * The topics this application publishes to and consumes from.
 *
 * <p>Nothing is published yet: nothing in the event model has been chosen for export. See
 * {@link com.hotel.integration.IntegrationConfiguration} for why that is a decision rather than an
 * omission.
 *
 * <p>Topics are versioned <em>in the name</em> ({@code hotel.something.v1}). A breaking change to a
 * payload means a new topic alongside the old one until every party has moved, never an in-place
 * change to a topic other systems already use.
 */
public final class IntegrationTopics {

    /** Inbound: guests' phones reporting their position. Becomes Hotel Proximity Translator. */
    public static final String POSITION_UPDATED_V1 = "hotel.position-updated.v1";

    private IntegrationTopics() {
    }
}
