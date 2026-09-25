package com.hotel.core.bookroom;

import com.hotel.core.shared.ModelSlice;
import org.axonframework.eventsourcing.configuration.EventSourcedEntityModule;
import org.axonframework.eventsourcing.configuration.EventSourcingConfigurer;
import org.axonframework.messaging.commandhandling.configuration.CommandHandlingModule;

import java.time.Clock;
import java.util.UUID;
import java.util.function.Supplier;

/** Registers the {@code book_room} slice. See {@link com.hotel.core.HotelDomainConfiguration}. */
public final class BookRoomConfiguration {

    public static final ModelSlice SLICE = ModelSlice.handling("book_room", "Book Room", BookRoom.class);

    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        return configure(configurer, Clock.systemUTC(), UUID::randomUUID);
    }

    /** Where {@code bookedAt} and {@code bookingId} come from. Tests fix both. */
    public static EventSourcingConfigurer configure(
            EventSourcingConfigurer configurer, Clock clock, Supplier<UUID> bookingIds) {
        var entity = EventSourcedEntityModule
                .autodetected(BookingBoundary.class, BookRoomCommandHandler.State.class);

        var commandHandling = CommandHandlingModule
                .named("BookRoom")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new BookRoomCommandHandler(clock, bookingIds));

        return configurer
                .registerEntity(entity)
                .registerCommandHandlingModule(commandHandling);
    }

    private BookRoomConfiguration() {
    }
}
