package com.hotel.core.checkin;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

import java.time.Clock;

/** Registers the {@code check_in} slice. See {@link com.hotel.core.HotelDomainConfiguration}. */
public final class CheckInConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("check_in", "Check-in", CheckIn.class);

    /** @param clock today's date and checkedInAt, in the hotel's time zone. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(CheckInBoundary.class, CheckInCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("CheckIn")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new CheckInCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private CheckInConfiguration() {
    }
}
