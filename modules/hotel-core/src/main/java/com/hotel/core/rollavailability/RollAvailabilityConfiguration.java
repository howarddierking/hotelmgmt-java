package com.hotel.core.rollavailability;

import com.hotel.core.shared.ModelSlice;
import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonRepository;
import com.hotel.core.trackbookingwindow.BookingWindowRepository;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.Clock;

/**
 * Registers the {@code roll_availability} slice: the command handler, and the
 * {@link AvailabilityMaintainer} that {@code hotel-app} runs on a schedule.
 */
public final class RollAvailabilityConfiguration {

    public static final ModelSlice SLICE =
            ModelSlice.handling("roll_availability", "Roll Availability", RollAvailability.class);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        return configure(configurer, Clock.systemUTC());
    }

    /** Where {@code rolledAt} comes from. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(RollTarget.class, RollAvailabilityCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("RollAvailability")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RollAvailabilityCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        AvailabilityMaintainer.class,
                        cfg -> new AvailabilityMaintainer(
                                cfg.getComponent(BookingWindowRepository.class),
                                cfg.getComponent(AvailabilityHorizonRepository.class),
                                cfg.getComponent(CommandGateway.class))));
    }

    private RollAvailabilityConfiguration() {
    }
}
