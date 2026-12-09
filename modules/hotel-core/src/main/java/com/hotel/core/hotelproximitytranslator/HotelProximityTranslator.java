package com.hotel.core.hotelproximitytranslator;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.time.Instant;

/**
 * The command the model names Hotel Proximity Translator: a guest was seen at this position at
 * {@code observedAt}. It decides whether that changes where a checked-in guest is.
 *
 * <p>Named for the model's element, like every command here, although the name reads like the
 * component rather than the message.
 */
public record HotelProximityTranslator(String email, double latitude, double longitude, Instant observedAt) {

    public HotelProximityTranslator {
        email = Require.text(email, "email");
        observedAt = Require.present(observedAt, "observedAt");
    }

    @TargetEntityId
    private Guest targetGuest() {
        return new Guest(email);
    }
}
