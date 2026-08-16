package com.hotel.core;

import com.hotel.core.room.RoomModuleConfiguration;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;

/**
 * Single entry point the composition root calls to register the entire domain.
 *
 * <p>As capabilities are added from the event model (guests, reservations, stays, folio…),
 * add one line here. Nothing else in the application needs to change.
 */
public final class HotelDomainConfiguration {

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        configurer = RoomModuleConfiguration.configure(configurer);
        return configurer;
    }

    private HotelDomainConfiguration() {
    }
}
