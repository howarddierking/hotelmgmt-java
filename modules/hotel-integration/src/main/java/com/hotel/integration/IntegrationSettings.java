package com.hotel.integration;

/**
 * Kafka connection settings. Locally this points at Redpanda, which speaks the Kafka
 * protocol — nothing in this module knows or cares which broker implementation is behind it.
 *
 * @param consumerGroupId stable across restarts, because it is what Kafka uses to remember
 *                        how far this application has consumed.
 */
public record IntegrationSettings(
        String bootstrapServers,
        String consumerGroupId,
        boolean inboundEnabled
) {

    public static IntegrationSettings defaults() {
        return new IntegrationSettings("localhost:19092", "hotel-app", true);
    }
}
