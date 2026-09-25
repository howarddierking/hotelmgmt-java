package com.hotel.core.register;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

/**
 * Every slice registers itself. Nothing outside the slice needs to know its internals —
 * {@link com.hotel.core.HotelDomainConfiguration} just calls {@link #configure}.
 */
public final class RegisterConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("register", "Register", Register.class);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(EmailAddress.class, RegisterCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("Register")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RegisterCommandHandler());

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private RegisterConfiguration() {
    }
}
