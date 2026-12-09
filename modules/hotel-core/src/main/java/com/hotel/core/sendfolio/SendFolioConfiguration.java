package com.hotel.core.sendfolio;

import com.hotel.core.services.EmailGateway;
import com.hotel.core.shared.ModelSlice;
import com.hotel.core.trackfolio.FolioRepository;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.Clock;

/**
 * Registers the {@code send_folio} slice: the command handler, and the {@link FolioMailer} that
 * {@code hotel-app} runs on a schedule. The {@link EmailGateway} is resolved from the component
 * registry.
 */
public final class SendFolioConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("send_folio", "Send Folio", RecordFolioSent.class);

    /** @param clock where sentAt comes from. Tests fix it. */
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer, Clock clock) {
        var entity = EventSourcedEntityModule
                .autodetected(FolioToSend.class, RecordFolioSentCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("RecordFolioSent")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RecordFolioSentCommandHandler(clock));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling)
                .componentRegistry(registry -> registry.registerComponent(
                        FolioMailer.class,
                        cfg -> new FolioMailer(
                                cfg.getComponent(FolioRepository.class),
                                cfg.getComponent(EmailGateway.class),
                                cfg.getComponent(CommandGateway.class))));
    }

    private SendFolioConfiguration() {
    }
}
