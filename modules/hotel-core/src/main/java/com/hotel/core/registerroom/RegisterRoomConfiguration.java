package com.hotel.core.registerroom;

import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

/**
 * Every slice registers itself. Nothing outside the slice needs to know its internals —
 * {@link com.hotel.core.HotelDomainConfiguration} just calls {@link #configure}.
 */
public final class RegisterRoomConfiguration {

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(RoomNumber.class, RegisterRoomCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("RegisterRoom")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RegisterRoomCommandHandler());

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private RegisterRoomConfiguration() {
    }
}
