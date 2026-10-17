package com.hotel.core.extendbookingwindow;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

/**
 * Registers the {@code extend_booking_window} slice: the command handler, and the
 * {@link WeekElapsedTranslation} that whatever delivers Week Elapsed calls.
 */
public final class ExtendBookingWindowConfiguration {

    public static final ModelSlice SLICE =
            ModelSlice.handling("extend_booking_window", "Extend Booking Window", ExtendBookingWindow.class);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(WeekOf.class, ExtendBookingWindowCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("ExtendBookingWindow")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new ExtendBookingWindowCommandHandler());

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        WeekElapsedTranslation.class,
                        cfg -> new WeekElapsedTranslation(cfg.getComponent(CommandGateway.class))));
    }

    private ExtendBookingWindowConfiguration() {
    }
}
