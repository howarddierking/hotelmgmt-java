package com.hotel.core.extendbookingwindow;

import com.hotel.core.HotelTestFixture;
import com.hotel.core.events.BookingWindowExtended;
import org.axonframework.test.fixture.AxonTestFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The extend-booking-window slice, transcribed from the event model.
 *
 * <p>The model's tests start from the external Week Elapsed. Here that is the translation followed
 * by the command it produces: {@code whenWeekElapsed} is exactly what {@link WeekElapsedTranslation#on}
 * sends, without needing a running command bus to send it.
 */
class ExtendBookingWindowTest {

    /** Filled in where the model's test declarations name no value. */
    private static final LocalDate SYNTHETIC_REQUIRED_THROUGH = LocalDate.parse("2027-04-10");

    private AxonTestFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = HotelTestFixture.slice(ExtendBookingWindowConfiguration::configure);
    }

    @AfterEach
    void tearDown() {
        fixture.stop();
    }

    // ---------------------------------------------------------------- the model's cases

    @Test
    void extendsTheWindowForANewWeek() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(whenWeekElapsed("2026-10-15"))
               .then()
               .success()
               .events(new BookingWindowExtended(LocalDate.parse("2026-10-12"), LocalDate.parse("2027-04-10")));
    }

    @Test
    void aMondayTickNamesItsOwnWeek() {
        fixture.given()
               .noPriorActivity()
               .when()
               .command(whenWeekElapsed("2026-10-19"))
               .then()
               .success()
               .events(new BookingWindowExtended(LocalDate.parse("2026-10-19"), LocalDate.parse("2027-04-17")));
    }

    @Test
    void ignoresASecondTickInTheSameWeek() {
        fixture.given()
               .event(new BookingWindowExtended(LocalDate.parse("2026-10-12"), SYNTHETIC_REQUIRED_THROUGH))
               .when()
               .command(whenWeekElapsed("2026-10-16"))
               .then()
               .success()
               .noEvents();
    }

    // ---------------------------------------------------------------- binding guards

    /** The week runs Monday to Sunday: a Sunday tick belongs to the week that began six days before. */
    @Test
    void aSundayTickBelongsToTheWeekBefore() {
        assertThat(WeekElapsedTranslation.translate(new WeekElapsed(LocalDate.parse("2026-10-18"))).weekOf())
                .isEqualTo(LocalDate.parse("2026-10-12"));
    }

    /** A different week's extension does not count as this week's (INV-3, INV-4). */
    @Test
    void anotherWeeksExtensionDoesNotCount() {
        fixture.given()
               .event(new BookingWindowExtended(LocalDate.parse("2026-10-05"), SYNTHETIC_REQUIRED_THROUGH))
               .when()
               .command(whenWeekElapsed("2026-10-15"))
               .then()
               .success()
               .events(new BookingWindowExtended(LocalDate.parse("2026-10-12"), LocalDate.parse("2027-04-10")));
    }

    @Test
    void rejectsAWeekThatIsNotAMonday() {
        assertThatThrownBy(() -> new ExtendBookingWindow(LocalDate.parse("2026-10-15")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Monday");
    }

    @Test
    void rejectsAnExtensionWithNoWeek() {
        assertThatThrownBy(() -> new ExtendBookingWindow(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weekOf");
    }

    private static ExtendBookingWindow whenWeekElapsed(String occurredAt) {
        return WeekElapsedTranslation.translate(new WeekElapsed(LocalDate.parse(occurredAt)));
    }
}
