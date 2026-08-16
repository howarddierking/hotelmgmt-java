package com.hotel.core.room;

import com.hotel.core.room.read.rooms.RoomsReadConfiguration;
import com.hotel.core.room.write.registerroom.RegisterRoomConfiguration;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;

/**
 * The "rooms" capability. Add each new slice's {@code configure} call here.
 */
public final class RoomModuleConfiguration {

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        // Write slices
        configurer = RegisterRoomConfiguration.configure(configurer);

        // Read slices
        configurer = RoomsReadConfiguration.configure(configurer);

        return configurer;
    }

    private RoomModuleConfiguration() {
    }
}
