package com.hotel.core.roominventory;

import com.hotel.core.shared.RoomType;
import com.hotel.core.events.RoomRegistered;
import com.hotel.core.shared.RoomId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reference read-slice test — the template to copy alongside each new projection.
 *
 * <p>A projection is a plain object with a port, so it needs no fixture and no database: feed
 * it events, assert on the repository.
 */
class RoomInventoryProjectionTest {

    private InMemoryRoomViewRepository repository;
    private RoomInventoryProjection projection;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRoomViewRepository();
        projection = new RoomInventoryProjection(repository);
    }

    @Test
    void projectsRegisteredRoom() {
        var roomId = RoomId.random();

        projection.on(new RoomRegistered(roomId, "101", RoomType.KING, 2));

        assertThat(repository.findById(roomId))
                .contains(new RoomView(roomId, "101", RoomType.KING, 2));
    }

    /**
     * The rule every projection has to satisfy. Streaming processors deliver at-least-once and
     * a replay re-applies the whole history, so applying an event twice must be
     * indistinguishable from applying it once. A projection that inserts rather than upserts
     * passes every other test and then fails the first time its token is reset.
     */
    @Test
    void isIdempotentUnderRedelivery() {
        var roomId = RoomId.random();
        var event = new RoomRegistered(roomId, "101", RoomType.KING, 2);

        projection.on(event);
        projection.on(event);

        assertThat(repository.findAll()).containsExactly(new RoomView(roomId, "101", RoomType.KING, 2));
    }

    @Test
    void listsRoomsOrderedByNumber() {
        projection.on(new RoomRegistered(RoomId.random(), "201", RoomType.SUITE, 4));
        projection.on(new RoomRegistered(RoomId.random(), "101", RoomType.KING, 2));

        assertThat(repository.findAll())
                .extracting(RoomView::roomNumber)
                .containsExactly("101", "201");
    }
}
