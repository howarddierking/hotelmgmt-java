package com.hotel.core.addroom;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.shared.DomainRuleViolatedException;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The add-room slice, transcribed from the event model.
 *
 * <p>Four cases come from the model. Where a model test names only some fields (TR-3), the rest
 * are filled with the synthetic values below and no assertion turns on them (TR-4).
 */
class AddRoomTest {

    /** Filled in where the model's test declarations name no value. Never asserted on. */
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "double";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(AddRoomConfiguration::configure);
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    @Test
    void addARoomToEmptyInventory() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new AddRoom(101, 1, "double", 2, SYNTHETIC_RATE))
               .then()
               .success()
               .events(new RoomAdded(101, 1, "double", 2, SYNTHETIC_RATE));
    }

    @Test
    void rejectDuplicateRoomNumber() {
        fixture.given()
               .event(new RoomAdded(101, 1, "double", 2, SYNTHETIC_RATE))
               .when()
               .command(new AddRoom(101, 1, "single", 1, SYNTHETIC_RATE))
               .then()
               .exceptionSatisfies(exception -> assertThat(exception)
                       .hasMessageContaining("A room with that number already exists"));
    }

    /**
     * The case that proves the boundary is narrow enough (INV-3). Without it, a boundary spanning
     * every room would pass every other test here and only show up as contention in production.
     */
    @Test
    void addsASecondRoomWhenTheNumberDiffersFromAnExistingOne() {
        fixture.given()
               .event(new RoomAdded(101, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE))
               .when()
               .command(new AddRoom(102, 1, "double", 2, SYNTHETIC_RATE))
               .then()
               .success()
               .events(new RoomAdded(102, 1, "double", 2, SYNTHETIC_RATE));
    }

    @Test
    void rejectsADuplicateRoomNumberEvenOnADifferentFloor() {
        fixture.given()
               .event(new RoomAdded(101, 1, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE))
               .when()
               .command(new AddRoom(101, 2, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE))
               .then()
               .exceptionSatisfies(exception -> assertThat(exception)
                       .hasMessageContaining("A room with that number already exists"));
    }

    @Test
    void rejectsARoomTypeOfAny() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new AddRoom(101, SYNTHETIC_FLOOR, "any", SYNTHETIC_CAPACITY, SYNTHETIC_RATE))
               .then()
               .noEvents()
               .exceptionSatisfies(exception -> assertThat(DomainRuleViolatedException.violationOf(exception).code())
                       .isEqualTo("room-type-reserved"));
    }

    @Test
    void rejectsARoomTypeOfANY() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new AddRoom(101, SYNTHETIC_FLOOR, "ANY", SYNTHETIC_CAPACITY, SYNTHETIC_RATE))
               .then()
               .noEvents()
               .exceptionSatisfies(exception -> assertThat(DomainRuleViolatedException.violationOf(exception).code())
                       .isEqualTo("room-type-reserved"));
    }

    // Commands are total (INV-2). The int fields are primitives and cannot be null, so roomType
    // and nightlyRate are the fields needing a guard.

    @Test
    void rejectsARoomWithNoRoomType() {
        assertThatThrownBy(() -> new AddRoom(101, 1, null, 2, SYNTHETIC_RATE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roomType");
    }

    @Test
    void rejectsARoomWithNoNightlyRate() {
        assertThatThrownBy(() -> new AddRoom(101, 1, "double", 2, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nightlyRate");
    }

    @Test
    void recordsTheNightlyRateTheManagerEntered() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(new AddRoom(101, 1, "double", 2, new BigDecimal("180.00")))
               .then()
               .success()
               .events(new RoomAdded(101, 1, "double", 2, new BigDecimal("180.00")));
    }
}
