package com.hotel.core.readyroom;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.events.RoomReadied;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.CLEANER;
import static com.hotel.core.Synthetic.EMAIL;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.checkedOut;
import static com.hotel.core.Synthetic.now;
import static com.hotel.core.Synthetic.refusedWith;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The ready-room slice, transcribed from the event model: one case per model test, then the binding's. */
class ReadyRoomTest {

    private static final Instant NOW = Instant.parse("2026-09-12T14:00:00Z");

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(c -> ReadyRoomConfiguration.configure(c, now(NOW.toString())));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    @Test
    void readiesARoomAfterACheckout() {
        fixture.given()
               .event(roomAdded(101)).event(checkedOut(BK_001, 101, EMAIL))
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .success()
               .events(new RoomReadied(101, "Sam", NOW));
    }

    @Test
    void refusesARoomThatWasNeverAdded() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-not-found"));
    }

    @Test
    void refusesARoomThatHasntBeenCheckedOut() {
        fixture.given()
               .event(roomAdded(101))
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-already-clean"));
    }

    @Test
    void refusesARoomAlreadyReadiedSinceItsLastCheckout() {
        fixture.given()
               .event(roomAdded(101)).event(checkedOut(BK_001, 101, EMAIL)).event(new RoomReadied(101, CLEANER, INSTANT))
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-already-clean"));
    }

    @Test
    void readiesAgainAfterALaterCheckout() {
        fixture.given()
               .event(roomAdded(101)).event(checkedOut(BK_001, 101, EMAIL)).event(new RoomReadied(101, CLEANER, INSTANT))
               .event(checkedOut(BK_002, 101, EMAIL))
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .success()
               .events(new RoomReadied(101, "Sam", NOW));
    }

    // ---------------------------------------------------------------- binding guards

    /** Another room's checkout gives this room nothing to clean (INV-3). */
    @Test
    void anotherRoomsCheckoutDoesNotCount() {
        fixture.given()
               .event(roomAdded(101)).event(checkedOut(BK_001, 102, EMAIL))
               .when()
               .command(new ReadyRoom(101, "Sam"))
               .then()
               .noEvents()
               .exceptionSatisfies(refusedWith("room-already-clean"));
    }

    @Test
    void rejectsAReadyingWithNoCleanedBy() {
        assertThatThrownBy(() -> new ReadyRoom(101, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cleanedBy");
    }

    private static RoomAdded roomAdded(int roomNumber) {
        return new RoomAdded(roomNumber, 1, "synthetic-room-type", 2, new BigDecimal("100.00"));
    }
}
