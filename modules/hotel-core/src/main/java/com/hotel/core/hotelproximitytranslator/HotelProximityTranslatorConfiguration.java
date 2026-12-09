package com.hotel.core.hotelproximitytranslator;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * Registers the {@code hotel_proximity_translator} slice: the command handler, and the
 * {@link PositionUpdatedTranslation} that {@code hotel-integration} feeds positions into.
 */
public final class HotelProximityTranslatorConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling(
            "hotel_proximity_translator", "Hotel Proximity Translator", HotelProximityTranslator.class);

    /** @param grounds the hotel's grounds, from configuration. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, HotelGrounds grounds) {
        var entity = EventSourcedEntityModule
                .autodetected(Guest.class, HotelProximityTranslatorCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("HotelProximityTranslator")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new HotelProximityTranslatorCommandHandler(grounds));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        PositionUpdatedTranslation.class,
                        cfg -> new PositionUpdatedTranslation(cfg.getComponent(CommandGateway.class))));
    }

    private HotelProximityTranslatorConfiguration() {
    }
}
