package com.hotel.app;

import com.hotel.api.HotelApi;
import com.hotel.app.observability.OpenTelemetrySpanFactory;
import com.hotel.app.schedule.HotelSchedule;
import com.hotel.core.HotelDomainConfiguration;
import com.hotel.core.checkoutautomation.CheckOutAutomation;
import com.hotel.core.extendbookingwindow.WeekElapsedTranslation;
import com.hotel.core.hotelproximitytranslator.PositionUpdatedTranslation;
import com.hotel.core.rollavailability.AvailabilityMaintainer;
import com.hotel.core.sendfolio.FolioMailer;
import com.hotel.core.settlefolio.FolioSettler;
import com.hotel.integration.IntegrationConfiguration;
import com.hotel.integration.inbound.PositionUpdatedConsumer;
import com.hotel.persistence.PersistenceConfiguration;
import io.axoniq.framework.axonserver.connector.api.AxonServerConfiguration;
import org.axonframework.common.configuration.AxonConfiguration;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.axonframework.messaging.core.MessageTypeResolver;
import org.axonframework.messaging.core.annotation.AnnotationMessageTypeResolver;
import org.axonframework.messaging.queryhandling.gateway.QueryGateway;
import org.axonframework.messaging.tracing.SpanFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.List;

/**
 * The composition root — the one place that knows about every module.
 *
 * <p>Startup order matters and is deliberate:
 * <ol>
 *   <li>infrastructure components are registered (event store connection, tracing, database,
 *       token store, integration publisher);</li>
 *   <li>the domain registers its slices;</li>
 *   <li>Axon starts, which starts the event processors;</li>
 *   <li>only then are the inbound doors opened — HTTP, then Kafka, then the schedule.</li>
 * </ol>
 * Accepting traffic before the processors are running would serve reads from a read model
 * that is not yet catching up.
 */
public final class HotelApplication {

    private static final Logger logger = LoggerFactory.getLogger(HotelApplication.class);

    private final HotelSettings settings;
    /** The hotel's clock, in its own time zone, shared by the domain and the schedule. */
    private final Clock clock;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private AxonConfiguration axonConfiguration;
    private HotelApi api;
    private HotelSchedule schedule;
    private PositionUpdatedConsumer positions;

    public HotelApplication(HotelSettings settings) {
        this.settings = settings;
        this.clock = Clock.system(settings.schedule().timeZone());
    }

    /**
     * A failed start must end the process. Axon's threads are not daemons, so without the exit a
     * node whose HTTP port was taken keeps running headless — still claiming event-processor
     * segments, and so silently taking projection work away from the node that did start.
     */
    public static void main(String[] args) {
        var application = new HotelApplication(HotelSettings.load());
        Runtime.getRuntime().addShutdownHook(new Thread(application::stop, "hotel-shutdown"));
        try {
            application.start();
        } catch (RuntimeException e) {
            logger.error("Hotel application failed to start; shutting down", e);
            System.exit(1);
        }
    }

    public void start() {
        axonConfiguration = configurer().start();

        var commandGateway = axonConfiguration.getComponent(CommandGateway.class);
        var queryGateway = axonConfiguration.getComponent(QueryGateway.class);

        api = new HotelApi(settings.api(), commandGateway, queryGateway);
        logger.info("HTTP API listening on port {}", api.start());

        positions = new PositionUpdatedConsumer(
                settings.integration(),
                axonConfiguration.getComponent(PositionUpdatedTranslation.class),
                jsonMapper);
        positions.start();

        schedule = new HotelSchedule(
                settings.schedule(),
                clock,
                axonConfiguration.getComponent(WeekElapsedTranslation.class),
                List.of(
                        new HotelSchedule.Sweep("Availability Maintainer",
                                axonConfiguration.getComponent(AvailabilityMaintainer.class)::sweep),
                        new HotelSchedule.Sweep("Check-out Automation",
                                axonConfiguration.getComponent(CheckOutAutomation.class)::sweep),
                        new HotelSchedule.Sweep("Folio Settler",
                                axonConfiguration.getComponent(FolioSettler.class)::sweep),
                        new HotelSchedule.Sweep("Folio Mailer",
                                axonConfiguration.getComponent(FolioMailer.class)::sweep)));
        schedule.start();

        logger.info("Hotel application started");
    }

    /**
     * Assembles the Axon configuration. Exposed separately from {@link #start()} so tests can
     * build the same configuration and swap individual components.
     */
    public EventSourcingConfigurer configurer() {
        var configurer = EventSourcingConfigurer.create();

        // --- Event store: Axon Server, running with DCB enabled -------------------------
        configurer.componentRegistry(registry -> registry.registerComponent(
                AxonServerConfiguration.class,
                config -> {
                    var axonServer = new AxonServerConfiguration();
                    axonServer.setServers(settings.axonServer().servers());
                    axonServer.setContext(settings.axonServer().context());
                    return axonServer;
                }
        ));

        // --- Message naming --------------------------------------------------------------
        // Honours @Message on payloads, so an event's stored type name is pinned by annotation
        // instead of being derived from its Java class name. Without this, the fully qualified
        // class name of every event becomes part of the event store's permanent contract and
        // moving a class between packages silently breaks EventCriteria matching against
        // already-written events. Falls back to class-based naming for anything unannotated.
        configurer.componentRegistry(registry -> registry.registerComponent(
                MessageTypeResolver.class,
                config -> new AnnotationMessageTypeResolver()
        ));

        // --- Tracing: registering a SpanFactory is the entire opt-in ---------------------
        // Axon's own enhancers then wrap the command bus, query bus, event store and every
        // event processor with tracing decorators.
        configurer.componentRegistry(registry -> registry.registerComponent(
                SpanFactory.class,
                config -> OpenTelemetrySpanFactory.usingGlobalOpenTelemetry(HotelDomainConfiguration.slices())
        ));

        // --- Read models and tracking tokens --------------------------------------------
        configurer = PersistenceConfiguration.configure(configurer, settings.database());

        // --- The domain ------------------------------------------------------------------
        configurer = HotelDomainConfiguration.configure(configurer, clock, settings.grounds());

        // --- Integration: Kafka, and the gateways the model calls ------------------------
        configurer = IntegrationConfiguration.configure(configurer, settings.integration(), jsonMapper);

        return configurer;
    }

    public void stop() {
        // Reverse of startup: stop accepting new work before tearing down what processes it.
        closeQuietly("Schedule", () -> {
            if (schedule != null) {
                schedule.close();
            }
        });
        closeQuietly("Position consumer", () -> {
            if (positions != null) {
                positions.close();
            }
        });
        closeQuietly("HTTP API", () -> {
            if (api != null) {
                api.close();
            }
        });
        closeQuietly("Axon configuration", () -> {
            if (axonConfiguration != null) {
                axonConfiguration.shutdown();
            }
        });
        logger.info("Hotel application stopped");
    }

    private static void closeQuietly(String what, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            logger.warn("Failed to shut down {} cleanly", what, e);
        }
    }
}
