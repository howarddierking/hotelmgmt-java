package com.hotel.core.checkoutautomation;

import com.hotel.core.shared.ModelSlice;
import com.hotel.core.trackguestpresence.GuestRosterRepository;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.Clock;

/**
 * Registers the {@code check_out_automation} slice: the command handler, and the
 * {@link CheckOutAutomation} that {@code hotel-app} runs on a schedule.
 */
public final class CheckOutAutomationConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling(
            "check_out_automation", "Check-out Automation", CheckOutDepartedGuest.class);

    /** @param clock the current time and the hotel's time zone, which the deadline is in. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(DepartureBoundary.class, CheckOutDepartedGuestCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("CheckOutDepartedGuest")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new CheckOutDepartedGuestCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        CheckOutAutomation.class,
                        cfg -> new CheckOutAutomation(
                                cfg.getComponent(GuestRosterRepository.class),
                                cfg.getComponent(CommandGateway.class),
                                clock)));
    }

    private CheckOutAutomationConfiguration() {
    }
}
