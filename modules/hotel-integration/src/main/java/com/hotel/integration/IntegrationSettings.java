package com.hotel.integration;

/**
 * Kafka connection settings. Locally this points at Redpanda, which speaks the Kafka protocol —
 * nothing in this module knows or cares which broker implementation is behind it.
 *
 * <p>Consumer settings (group id, topic subscriptions) will come back with the first inbound
 * slice; there is nothing consuming today.
 */
public record IntegrationSettings(String bootstrapServers) {

    public static IntegrationSettings defaults() {
        return new IntegrationSettings("localhost:19092");
    }
}
