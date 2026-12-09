package com.hotel.core.hotelproximitytranslator;

import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * Turns the external Position Updated into the Hotel Proximity Translator command. The position's
 * {@code timestamp} becomes {@code observedAt}, when the guest was seen.
 */
public final class PositionUpdatedTranslation {

    private final CommandGateway commandGateway;

    public PositionUpdatedTranslation(CommandGateway commandGateway) {
        this.commandGateway = commandGateway;
    }

    public void on(PositionUpdated event) {
        commandGateway.sendAndWait(translate(event));
    }

    static HotelProximityTranslator translate(PositionUpdated event) {
        return new HotelProximityTranslator(event.email(), event.latitude(), event.longitude(), event.timestamp());
    }
}
