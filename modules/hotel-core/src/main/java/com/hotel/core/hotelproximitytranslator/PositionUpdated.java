package com.hotel.core.hotelproximitytranslator;

import com.hotel.core.shared.Require;

import java.time.Instant;

/**
 * The external Position Updated: a guest's phone reporting where it is.
 *
 * <p>Not one of the hotel's events, and never stored. Whatever delivers it (today a Kafka topic
 * read by {@code hotel-integration}) hands it to {@link PositionUpdatedTranslation#on}, which turns
 * it into a command the domain may ignore.
 */
public record PositionUpdated(String email, double latitude, double longitude, Instant timestamp) {

    public PositionUpdated {
        email = Require.text(email, "email");
        timestamp = Require.present(timestamp, "timestamp");
    }
}
