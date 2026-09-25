package com.hotel.core;

import com.hotel.core.addroom.AddRoomConfiguration;
import com.hotel.core.bookroom.BookRoomConfiguration;
import com.hotel.core.register.RegisterConfiguration;
import com.hotel.core.viewroomavailability.ViewRoomAvailabilityConfiguration;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;

/**
 * Single entry point the composition root calls to register the entire domain.
 *
 * <p>One line per slice, in a flat list. There is deliberately no intermediate grouping by
 * entity or capability: with Dynamic Consistency Boundaries a slice is not "part of" any
 * entity — it picks whatever boundary its own decision needs — so grouping slices under a
 * thing would assert a relationship the model does not have.
 *
 * <p>This list growing long is fine, and is a more honest picture of the system than a
 * shallow tree of aggregates would be. Order does not matter; each slice registers itself
 * independently.
 */
public final class HotelDomainConfiguration {

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        configurer = RegisterConfiguration.configure(configurer);
        configurer = AddRoomConfiguration.configure(configurer);
        configurer = ViewRoomAvailabilityConfiguration.configure(configurer);
        configurer = BookRoomConfiguration.configure(configurer);
        return configurer;
    }

    private HotelDomainConfiguration() {
    }
}
