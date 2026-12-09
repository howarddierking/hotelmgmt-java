package com.hotel.persistence;

import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonRepository;
import com.hotel.core.trackbookingwindow.BookingWindowRepository;
import com.hotel.core.trackfolio.FolioRepository;
import com.hotel.core.trackguestpresence.GuestRosterRepository;
import com.hotel.core.viewbookinglookup.BookingLookupRepository;
import com.hotel.core.viewcleaningschedule.CleaningScheduleRepository;
import com.hotel.core.viewroomavailability.RoomAvailabilityRepository;
import com.hotel.core.viewroominventory.RoomInventoryRepository;
import com.hotel.core.viewsalesreport.SalesReportRepository;
import com.hotel.persistence.trackavailabilityhorizon.JdbcAvailabilityHorizonRepository;
import com.hotel.persistence.trackbookingwindow.JdbcBookingWindowRepository;
import com.hotel.persistence.trackfolio.JdbcFolioRepository;
import com.hotel.persistence.trackguestpresence.JdbcGuestRosterRepository;
import com.hotel.persistence.viewbookinglookup.JdbcBookingLookupRepository;
import com.hotel.persistence.viewcleaningschedule.JdbcCleaningScheduleRepository;
import com.hotel.persistence.viewroomavailability.JdbcRoomAvailabilityRepository;
import com.hotel.persistence.viewroominventory.JdbcRoomInventoryRepository;
import com.hotel.persistence.viewsalesreport.JdbcSalesReportRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.axonframework.conversion.GeneralConverter;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.core.unitofwork.transaction.TransactionManager;
import org.axonframework.messaging.core.unitofwork.transaction.jdbc.JdbcTransactionalExecutorProvider;
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore;
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jdbc.JdbcTokenStore;
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jdbc.JdbcTokenStoreConfiguration;
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jdbc.PostgresTokenTableFactory;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;

/**
 * Binds the read-side ports to Postgres and gives streaming event processors a durable
 * place to keep their tracking tokens.
 *
 * <p>Without a persistent token store, every restart would replay the entire event stream
 * and every projection would be rebuilt from scratch — fine in a demo, quietly ruinous once
 * the stream is large.
 *
 * <p>Flyway owns the read-model schema; Axon's token table is created by Axon itself and is
 * deliberately not under Flyway's control. Each read slice adds a migration and one repository
 * binding below.
 */
public final class PersistenceConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(PersistenceConfiguration.class);

    public static EventSourcingConfigurer configure(
            EventSourcingConfigurer configurer,
            DatabaseSettings settings
    ) {
        DataSource dataSource = createDataSource(settings);
        migrate(dataSource);

        return configurer.componentRegistry(registry -> registry
                .registerComponent(DataSource.class, cfg -> dataSource)

                // Makes a JDBC connection available on every unit of work, which the JDBC token
                // store requires. Axon's default UnitOfWorkFactory picks this component up
                // automatically; without it, token reads fail with "A connection executor must
                // be present in the processing context".
                .registerComponent(TransactionManager.class, cfg -> new JdbcTransactionManager(dataSource))

                // Overrides Axon's default InMemoryTokenStore.
                .registerComponent(TokenStore.class, cfg -> {
                    var tokenStore = new JdbcTokenStore(
                            new JdbcTransactionalExecutorProvider(dataSource),
                            // GeneralConverter, not the bare Converter interface: Axon registers
                            // three Converter subtypes (general, message, event) and asking for
                            // the supertype is ambiguous. Tokens are plain objects, so the
                            // general-purpose converter is the right one.
                            cfg.getComponent(GeneralConverter.class),
                            JdbcTokenStoreConfiguration.DEFAULT
                    );
                    // Axon owns this table's DDL; the statement is CREATE TABLE IF NOT EXISTS.
                    tokenStore.createSchema(PostgresTokenTableFactory.INSTANCE);
                    return tokenStore;
                })

                // Read-model adapters. One line per read slice that needs storage.
                .registerComponent(RoomAvailabilityRepository.class,
                                   cfg -> new JdbcRoomAvailabilityRepository(dataSource))
                .registerComponent(RoomInventoryRepository.class,
                                   cfg -> new JdbcRoomInventoryRepository(dataSource))
                .registerComponent(BookingWindowRepository.class,
                                   cfg -> new JdbcBookingWindowRepository(dataSource))
                .registerComponent(AvailabilityHorizonRepository.class,
                                   cfg -> new JdbcAvailabilityHorizonRepository(dataSource))
                .registerComponent(BookingLookupRepository.class,
                                   cfg -> new JdbcBookingLookupRepository(dataSource))
                .registerComponent(CleaningScheduleRepository.class,
                                   cfg -> new JdbcCleaningScheduleRepository(dataSource))
                .registerComponent(GuestRosterRepository.class,
                                   cfg -> new JdbcGuestRosterRepository(dataSource))
                .registerComponent(FolioRepository.class,
                                   cfg -> new JdbcFolioRepository(dataSource))
                .registerComponent(SalesReportRepository.class,
                                   cfg -> new JdbcSalesReportRepository(dataSource))
        );
    }

    private static DataSource createDataSource(DatabaseSettings settings) {
        var config = new HikariConfig();
        config.setJdbcUrl(settings.jdbcUrl());
        config.setUsername(settings.username());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(settings.maximumPoolSize());
        config.setPoolName("hotel-readmodel");
        return new HikariDataSource(config);
    }

    private static void migrate(DataSource dataSource) {
        var result = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();
        logger.info("Read-model schema at version {} ({} migration(s) applied)",
                    result.targetSchemaVersion, result.migrationsExecuted);
    }

    private PersistenceConfiguration() {
    }
}
