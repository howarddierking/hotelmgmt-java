package com.hotel.core.addroom;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

/**
 * Every slice registers itself. Nothing outside the slice needs to know its internals —
 * {@link com.hotel.core.HotelDomainConfiguration} just calls {@link #configure}.
 */
public final class AddRoomConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("add_room", "Add Room", AddRoom.class);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(RoomNumber.class, AddRoomCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("AddRoom")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new AddRoomCommandHandler());

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private AddRoomConfiguration() {
    }
}
