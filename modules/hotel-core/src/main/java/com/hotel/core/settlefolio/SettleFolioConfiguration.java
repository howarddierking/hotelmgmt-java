package com.hotel.core.settlefolio;

import com.hotel.core.services.PaymentGateway;
import com.hotel.core.shared.ModelSlice;
import com.hotel.core.trackfolio.FolioRepository;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.Clock;

/**
 * Registers the {@code settle_folio} slice: the command handler, and the {@link FolioSettler} that
 * {@code hotel-app} runs on a schedule. The {@link PaymentGateway} is resolved from the component
 * registry.
 */
public final class SettleFolioConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("settle_folio", "Settle Folio", SettleFolio.class);

    /** @param clock settledAt and failedAt, and the zone the day of checkout is read in. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(FolioToSettle.class, SettleFolioCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("SettleFolio")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new SettleFolioCommandHandler(
                        clock, c.getComponent(PaymentGateway.class)));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        FolioSettler.class,
                        cfg -> new FolioSettler(
                                cfg.getComponent(FolioRepository.class),
                                cfg.getComponent(CommandGateway.class))));
    }

    private SettleFolioConfiguration() {
    }
}
