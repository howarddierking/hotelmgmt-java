package com.hotel.core.checkout;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

import java.time.Clock;

/** Registers the {@code check_out} slice. See {@link com.hotel.core.HotelDomainConfiguration}. */
public final class CheckOutConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("check_out", "Check Out", CheckOut.class);

    /** @param clock where checkedOutAt comes from. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(BookingId.class, CheckOutCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("CheckOut")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new CheckOutCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private CheckOutConfiguration() {
    }
}
