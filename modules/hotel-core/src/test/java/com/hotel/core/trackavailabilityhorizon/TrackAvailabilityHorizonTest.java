package com.hotel.core.trackavailabilityhorizon;

import com.hotel.core.events.AvailabilityRolled;
import com.hotel.core.events.RoomAdded;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** The track-availability-horizon slice, transcribed from the event model: one case per model test. */
class TrackAvailabilityHorizonTest {

    /** Filled in where the model's test declarations name no value. Never asserted on. */
    private static final int SYNTHETIC_FLOOR = 1;
    private static final String SYNTHETIC_TYPE = "synthetic-room-type";
    private static final int SYNTHETIC_CAPACITY = 2;
    private static final BigDecimal SYNTHETIC_RATE = new BigDecimal("100.00");
    private static final LocalDate SYNTHETIC_FROM_NIGHT = LocalDate.parse("2026-10-12");
    private static final Instant SYNTHETIC_ROLLED_AT = Instant.parse("2026-01-01T00:00:00Z");

    private InMemoryAvailabilityHorizonRepository repository;
    private AvailabilityHorizonProjection projection;

    @BeforeEach
    void setUp() {
        repository = new InMemoryAvailabilityHorizonRepository();
        projection = new AvailabilityHorizonProjection(repository);
    }

    @Test
    void aNewRoomHasNotBeenSeeded() {
        projection.on(new RoomAdded(101, SYNTHETIC_FLOOR, "Double", 2, new BigDecimal("180.00")));

        assertThat(repository.all()).containsExactly(new AvailabilityHorizonEntry(101, "Double", 2, new BigDecimal("180.00"), null));
    }

    @Test
    void aRollRecordsHowFarTheRoomIsSeeded() {
        projection.on(roomAdded(101));
        projection.on(rolled(101, "2026-10-12", "2027-04-10"));

        assertThat(repository.all()).singleElement()
                .extracting(AvailabilityHorizonEntry::seededThrough).isEqualTo(LocalDate.parse("2027-04-10"));
    }

    @Test
    void aLaterRollExtendsIt() {
        projection.on(roomAdded(101));
        projection.on(rolled(101, SYNTHETIC_FROM_NIGHT.toString(), "2027-04-10"));
        projection.on(rolled(101, SYNTHETIC_FROM_NIGHT.toString(), "2027-04-17"));

        assertThat(repository.all()).singleElement()
                .extracting(AvailabilityHorizonEntry::seededThrough).isEqualTo(LocalDate.parse("2027-04-17"));
    }

    /** Not in the model: an older roll redelivered after a newer one must not pull the horizon back. */
    @Test
    void aRedeliveredOlderRollDoesNotMoveItBack() {
        projection.on(roomAdded(101));
        projection.on(rolled(101, SYNTHETIC_FROM_NIGHT.toString(), "2027-04-17"));
        projection.on(rolled(101, SYNTHETIC_FROM_NIGHT.toString(), "2027-04-10"));

        assertThat(repository.all()).singleElement()
                .extracting(AvailabilityHorizonEntry::seededThrough).isEqualTo(LocalDate.parse("2027-04-17"));
    }

    private static RoomAdded roomAdded(int roomNumber) {
        return new RoomAdded(roomNumber, SYNTHETIC_FLOOR, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE);
    }

    private static AvailabilityRolled rolled(int roomNumber, String fromNight, String throughNight) {
        return new AvailabilityRolled(roomNumber, SYNTHETIC_TYPE, SYNTHETIC_CAPACITY, SYNTHETIC_RATE,
                LocalDate.parse(fromNight), LocalDate.parse(throughNight), SYNTHETIC_ROLLED_AT);
    }
}
