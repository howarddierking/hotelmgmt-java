package com.hotel.core.room.write.registerroom;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.room.RoomType;
import com.hotel.core.room.events.RoomRegistered;
import com.hotel.core.shared.ids.RoomId;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reference slice test — the template to copy alongside each new write slice.
 *
 * <p>The given/when/then reads as the event model does: given these facts, when this command,
 * then these new facts (or this refusal). Tests are written against events and commands only,
 * never against the internal {@code State} class, so refactoring how state is folded never
 * breaks them.
 */
class RegisterRoomTest {

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(RegisterRoomConfiguration::configure);
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    @Test
    void givenNoRooms_whenRegisterRoom_thenRoomRegistered() {
        var roomId = RoomId.random();

        fixture.given()
               .noPriorActivity()
               .when()
               .command(new RegisterRoom(roomId, "101", RoomType.KING, 2))
               .then()
               .success()
               .events(new RoomRegistered(roomId, "101", RoomType.KING, 2));
    }

    /**
     * The point of the whole slice: the consistency boundary is the room <em>number</em>, so a
     * second claim on it is refused even though it carries a different room id.
     */
    @Test
    void givenRoomNumberTaken_whenRegisterSameNumber_thenRejected() {
        fixture.given()
               .event(new RoomRegistered(RoomId.random(), "101", RoomType.KING, 2))
               .when()
               .command(new RegisterRoom(RoomId.random(), "101", RoomType.SUITE, 4))
               .then()
               .exceptionSatisfies(exception -> assertThat(exception)
                       .hasMessageContaining("Room number '101' is already registered"));
    }

    /**
     * The complement, and the reason DCB is worth the trouble: a different room number is a
     * different boundary, so these two registrations never contend with each other.
     */
    @Test
    void givenRoomNumberTaken_whenRegisterDifferentNumber_thenRoomRegistered() {
        var roomId = RoomId.random();

        fixture.given()
               .event(new RoomRegistered(RoomId.random(), "101", RoomType.KING, 2))
               .when()
               .command(new RegisterRoom(roomId, "102", RoomType.TWIN, 2))
               .then()
               .success()
               .events(new RoomRegistered(roomId, "102", RoomType.TWIN, 2));
    }
}
