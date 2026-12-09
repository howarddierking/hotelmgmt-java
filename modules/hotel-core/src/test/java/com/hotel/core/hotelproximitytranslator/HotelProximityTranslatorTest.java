package com.hotel.core.hotelproximitytranslator;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.GuestArrivedAtHotel;
import com.hotel.core.events.GuestLeftHotel;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static com.hotel.core.Synthetic.BK_001;
import static com.hotel.core.Synthetic.BK_002;
import static com.hotel.core.Synthetic.CHECK_OUT;
import static com.hotel.core.Synthetic.INSTANT;
import static com.hotel.core.Synthetic.NAME;
import static com.hotel.core.Synthetic.ROOM;
import static com.hotel.core.Synthetic.instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The hotel-proximity-translator slice, transcribed from the event model. The model's {@code when}
 * is an external Position Updated; each case translates it as the inbound adapter does, then sends
 * the command that translation produced. The grounds are the model's.
 */
class HotelProximityTranslatorTest {

    private static final String ADA = "ada@example.com";
    private static final double AWAY_LAT = 47.6300;
    private static final double AWAY_LON = -122.3400;
    private static final double HOTEL_LAT = 47.6205;
    private static final double HOTEL_LON = -122.3490;

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(c -> HotelProximityTranslatorConfiguration.configure(c, HotelGrounds.MODEL));
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    @Test
    void recordsACheckedInGuestLeavingTheHotel() {
        fixture.given()
               .event(checkedIn(BK_001))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .events(new GuestLeftHotel(ADA, instant("2026-09-11T14:30:00Z")));
    }

    @Test
    void ignoresAGuestAlreadyAway() {
        fixture.given()
               .event(checkedIn(BK_001)).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T18:05:00Z"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void recordsAGuestComingBack() {
        fixture.given()
               .event(checkedIn(BK_001)).event(new GuestLeftHotel(ADA, INSTANT))
               .when()
               .command(seen(HOTEL_LAT, HOTEL_LON, "2026-09-11T18:05:00Z"))
               .then()
               .success()
               .events(new GuestArrivedAtHotel(ADA, instant("2026-09-11T18:05:00Z")));
    }

    @Test
    void ignoresAGuestAlreadyAtTheHotel() {
        fixture.given()
               .event(checkedIn(BK_001))
               .when()
               .command(seen(HOTEL_LAT, HOTEL_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void ignoresAGuestWhoIsntCheckedIn() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void ignoresAGuestWhoHasCheckedOut() {
        fixture.given()
               .event(checkedIn(BK_001)).event(checkedOut(BK_001))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .noEvents();
    }

    @Test
    void aNewCheckInStartsTheGuestAtTheHotel() {
        fixture.given()
               .event(checkedIn(BK_001)).event(new GuestLeftHotel(ADA, INSTANT)).event(checkedOut(BK_001))
               .event(checkedIn(BK_002))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T18:05:00Z"))
               .then()
               .success()
               .events(new GuestLeftHotel(ADA, instant("2026-09-11T18:05:00Z")));
    }

    // ---------------------------------------------------------------- binding guards

    /** Another guest's check-in doesn't make this one tracked (INV-3). */
    @Test
    void anotherGuestsCheckInDoesNotCount() {
        fixture.given()
               .event(new CheckedIn(BK_001, "grace@example.com", NAME, ROOM, CHECK_OUT, INSTANT))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .noEvents();
    }

    /** A guest with two bookings is still checked in after one of them checks out. */
    @Test
    void checkingOutOneOfTwoBookingsLeavesTheGuestCheckedIn() {
        fixture.given()
               .event(checkedIn(BK_001)).event(checkedIn(BK_002)).event(checkedOut(BK_002))
               .when()
               .command(seen(AWAY_LAT, AWAY_LON, "2026-09-11T14:30:00Z"))
               .then()
               .success()
               .events(new GuestLeftHotel(ADA, instant("2026-09-11T14:30:00Z")));
    }

    @Test
    void translatesAPositionUpdateFieldForField() {
        var observedAt = instant("2026-09-11T14:30:00Z");

        assertThat(PositionUpdatedTranslation.translate(new PositionUpdated(ADA, AWAY_LAT, AWAY_LON, observedAt)))
                .isEqualTo(new HotelProximityTranslator(ADA, AWAY_LAT, AWAY_LON, observedAt));
    }

    @Test
    void theGroundsIncludeTheirEdges() {
        assertThat(HotelGrounds.MODEL.contains(47.6200, -122.3500)).isTrue();
        assertThat(HotelGrounds.MODEL.contains(47.6210, -122.3480)).isTrue();
        assertThat(HotelGrounds.MODEL.contains(47.6211, -122.3490)).isFalse();
        assertThat(HotelGrounds.MODEL.contains(47.6205, -122.3479)).isFalse();
    }

    @Test
    void rejectsGroundsWhoseMinimumsExceedTheirMaximums() {
        assertThatThrownBy(() -> new HotelGrounds(47.63, 47.62, -122.35, -122.34))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAPositionWithNoEmail() {
        assertThatThrownBy(() -> new PositionUpdated(" ", AWAY_LAT, AWAY_LON, INSTANT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsAPositionWithNoTimestamp() {
        assertThatThrownBy(() -> new PositionUpdated(ADA, AWAY_LAT, AWAY_LON, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timestamp");
    }

    @Test
    void rejectsATranslatorCommandWithNoObservedAt() {
        assertThatThrownBy(() -> new HotelProximityTranslator(ADA, AWAY_LAT, AWAY_LON, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("observedAt");
    }

    private static HotelProximityTranslator seen(double latitude, double longitude, String timestamp) {
        return PositionUpdatedTranslation.translate(new PositionUpdated(ADA, latitude, longitude, Instant.parse(timestamp)));
    }

    private static CheckedIn checkedIn(UUID bookingId) {
        return new CheckedIn(bookingId, ADA, NAME, ROOM, CHECK_OUT, INSTANT);
    }

    private static CheckedOut checkedOut(UUID bookingId) {
        return new CheckedOut(bookingId, ROOM, ADA, CHECK_OUT, INSTANT);
    }
}
