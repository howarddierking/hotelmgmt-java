package com.hotel.core.rollavailability;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomAdded;
import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonEntry;
import com.hotel.core.trackbookingwindow.BookingWindow;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The roll-availability slice, transcribed from the event model: the command's cases against an Axon
 * fixture, and the Availability Maintainer's cases against its rule, {@code rollsNeeded}.
 */
class RollAvailabilityTest {

    /** Filled in where the model's test declarations name no value. */
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "synthetic-room-type";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");
    private static final BigDecimal RATE = new BigDecimal("180.00");
    private static final Instant SYNTHETIC_ROLLED_AT = Instant.parse("2026-01-01T00:00:00Z");

    /** What the system assigns as rolledAt in these tests. */
    private static final Instant NOW = Instant.parse("2026-10-12T00:00:00Z");

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(configurer ->
                RollAvailabilityConfiguration.configure(configurer, Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    // ---------------------------------------------------------------- the command

    @Test
    void rollsARoomsAvailability() {
        fixture.given()
               .event(new RoomAdded(101, SYNTHETIC_FLOOR, "Double", 2, RATE))
               .when()
               .command(new RollAvailability(101, "Double", 2, RATE, date("2026-10-12"), date("2027-04-10")))
               .then()
               .success()
               .events(new AvailabilityRolled(101, "Double", 2, RATE, date("2026-10-12"), date("2027-04-10"), NOW));
    }

    @Test
    void refusesARoomThatWasNeverAdded() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(roll(101, "2026-10-12", "2027-04-10"))
               .then()
               .noEvents()
               .exceptionSatisfies(exception -> assertThat(DomainRuleViolatedException.violationOf(exception))
                       .isNotNull()
                       .extracting(violation -> violation.code())
                       .isEqualTo("room-not-found"));
    }

    @Test
    void doesNothingWhenTheRoomIsAlreadySeededThatFar() {
        fixture.given()
               .event(roomAdded(101))
               .event(rolled(101, "2026-10-12", "2027-04-10"))
               .when()
               .command(roll(101, "2026-10-12", "2027-04-10"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void rollsARoomForwardIntoANewWeek() {
        fixture.given()
               .event(roomAdded(101))
               .event(rolled(101, "2026-10-12", "2027-04-10"))
               .when()
               .command(roll(101, "2026-10-19", "2027-04-17"))
               .then()
               .success()
               .events(new AvailabilityRolled(101, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE,
                       date("2026-10-19"), date("2027-04-17"), NOW));
    }

    // ---------------------------------------------------------------- the Availability Maintainer

    @Test
    void rollsARoomThatHasNeverBeenSeeded() {
        assertThat(AvailabilityMaintainer.rollsNeeded(
                window("2026-10-12", "2027-04-10"),
                List.of(new AvailabilityHorizonEntry(101, "Double", 2, RATE, null))))
                .containsExactly(new RollAvailability(101, "Double", 2, RATE, date("2026-10-12"), date("2027-04-10")));
    }

    @Test
    void leavesARoomThatIsAlreadySeededThroughTheWindow() {
        assertThat(AvailabilityMaintainer.rollsNeeded(
                window("2026-10-12", "2027-04-10"),
                List.of(horizon(101, "2027-04-10"))))
                .isEmpty();
    }

    @Test
    void rollsOnlyTheRoomsBehindANewWeek() {
        assertThat(AvailabilityMaintainer.rollsNeeded(
                window("2026-10-19", "2027-04-17"),
                List.of(horizon(101, "2027-04-10"), horizon(102, "2027-04-17"))))
                .containsExactly(roll(101, "2026-10-19", "2027-04-17"));
    }

    @Test
    void rollsNothingBeforeThereIsAWindow() {
        assertThat(AvailabilityMaintainer.rollsNeeded(
                Optional.empty(),
                List.of(new AvailabilityHorizonEntry(101, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE, null))))
                .isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private static LocalDate date(String value) {
        return LocalDate.parse(value);
    }

    private static RoomAdded roomAdded(int roomNumber) {
        return new RoomAdded(roomNumber, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE);
    }

    private static AvailabilityRolled rolled(int roomNumber, String fromNight, String throughNight) {
        return new AvailabilityRolled(roomNumber, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE,
                date(fromNight), date(throughNight), SYNTHETIC_ROLLED_AT);
    }

    private static RollAvailability roll(int roomNumber, String fromNight, String throughNight) {
        return new RollAvailability(roomNumber, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE, date(fromNight), date(throughNight));
    }

    private static Optional<BookingWindow> window(String weekOf, String requiredThrough) {
        return Optional.of(new BookingWindow(date(weekOf), date(requiredThrough)));
    }

    private static AvailabilityHorizonEntry horizon(int roomNumber, String seededThrough) {
        return new AvailabilityHorizonEntry(roomNumber, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE, date(seededThrough));
    }
}
