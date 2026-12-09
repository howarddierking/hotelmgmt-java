package com.hotel.core.readyroom;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

import java.time.Clock;

/** Registers the {@code ready_room} slice. See {@link com.hotel.core.HotelDomainConfiguration}. */
public final class ReadyRoomConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("ready_room", "Ready Room", ReadyRoom.class);

    /** @param clock where readiedAt comes from. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(RoomToReady.class, ReadyRoomCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("ReadyRoom")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new ReadyRoomCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private ReadyRoomConfiguration() {
    }
}
