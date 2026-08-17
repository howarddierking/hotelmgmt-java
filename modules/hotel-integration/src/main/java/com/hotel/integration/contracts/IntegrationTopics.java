package com.hotel.integration.contracts;

/**
 * The topics this application publishes to and consumes from.
 *
 * <p>Empty for now — nothing in the event model has been chosen for export yet. See
 * {@link com.hotel.integration.IntegrationConfiguration} for why that is a decision rather
 * than an omission.
 *
 * <p>When topics are added, version them <em>in the name</em> ({@code hotel.something.v1}). A
 * breaking change to a payload means a new topic published alongside the old one until
 * consumers have migrated — never an in-place change to a topic other systems already read.
 */
public final class IntegrationTopics {

    private IntegrationTopics() {
    }
}
