package com.hotel.core.viewroominventory;

import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomBooked;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The view-room-inventory slice, transcribed from the event model: one case per model test.
 *
 * <p>Like {@code ViewRoomAvailabilityTest}, there is no Axon fixture: the projection and the query
 * handler share an in-memory port. Events are delivered the way a processor delivers them, to
 * whichever {@code @EventHandler} takes that event type and to nothing if none does, so a model
 * test that gives an event the projection ignores runs as written.
 */
class ViewRoomInventoryTest {

    /** Filled in where the model's test declarations name no value. Never asserted on. */
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "synthetic-room-type";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");

    private InMemoryRoomInventoryRepository repository;
    private RoomInventoryProjection projection;
    private RoomInventoryQueryHandler queries;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRoomInventoryRepository();
        projection = new RoomInventoryProjection(repository);
        queries = new RoomInventoryQueryHandler(repository);
    }

    @Test
    void listsEveryRoomThatHasBeenAdded() {
        given(new RoomAdded(101, 1, "Double", 2, SYNTHETIC_RATE),
              new RoomAdded(102, 1, "Suite", 4, SYNTHETIC_RATE));

        // The model's test names no rate, so the assertion leaves it out (TR-4).
        assertThat(viewRoomManagement())
                .extracting(RoomInventoryEntry::roomNumber, RoomInventoryEntry::floor,
                        RoomInventoryEntry::roomType, RoomInventoryEntry::capacity)
                .containsExactly(tuple(101, 1, "Double", 2), tuple(102, 1, "Suite", 4));
    }

    /** The row carries the nightly rate Room Added recorded, as the model's declaration says. */
    @Test
    void carriesTheRoomsNightlyRate() {
        given(new RoomAdded(101, 1, "Double", 2, new BigDecimal("180.00")));

        assertThat(viewRoomManagement()).extracting(RoomInventoryEntry::nightlyRate)
                .containsExactly(new BigDecimal("180.00"));
    }

    @Test
    void listsRoomsInRoomNumberOrder() {
        given(roomAdded(205), roomAdded(101));

        assertThat(viewRoomManagement()).extracting(RoomInventoryEntry::roomNumber).containsExactly(101, 205);
    }

    @Test
    void listsNothingWhenNoRoomsHaveBeenAdded() {
        assertThat(viewRoomManagement()).isEmpty();
    }

    @Test
    void aBookingDoesNotRemoveARoomFromTheInventory() {
        given(roomAdded(101),
              new RoomBooked(UUID.fromString("00000000-0000-0000-0000-000000000001"), 101,
                      "synthetic@example.invalid", LocalDate.parse("2026-09-10"), LocalDate.parse("2026-09-12"),
                      "tok-synthetic", SYNTHETIC_RATE, SYNTHETIC_RATE, SYNTHETIC_RATE, "auth-synthetic",
                      Instant.parse("2026-01-01T00:00:00Z")));

        assertThat(viewRoomManagement()).extracting(RoomInventoryEntry::roomNumber).containsExactly(101);
    }

    /** Not in the model: redelivery and replay must leave one row per room. */
    @Test
    void isIdempotentUnderRedeliveryOfARoomAdded() {
        given(roomAdded(101), roomAdded(101));

        assertThat(viewRoomManagement()).hasSize(1);
    }

    private List<RoomInventoryEntry> viewRoomManagement() {
        return queries.handle(new ListRoomInventory()).rooms();
    }

    private static RoomAdded roomAdded(int roomNumber) {
        return new RoomAdded(roomNumber, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE);
    }

    private void given(Object... events) {
        for (Object event : events) {
            Arrays.stream(RoomInventoryProjection.class.getDeclaredMethods())
                  .filter(method -> method.isAnnotationPresent(EventHandler.class))
                  .filter(method -> method.getParameterCount() == 1
                          && method.getParameterTypes()[0].isInstance(event))
                  .forEach(method -> invoke(method, event));
        }
    }

    private void invoke(Method handler, Object event) {
        try {
            handler.setAccessible(true);
            handler.invoke(projection, event);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new AssertionError("Delivering " + event + " failed", e);
        }
    }
}
