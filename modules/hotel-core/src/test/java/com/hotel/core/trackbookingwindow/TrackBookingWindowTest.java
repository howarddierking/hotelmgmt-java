package com.hotel.core.trackbookingwindow;

import com.hotel.core.events.BookingWindowExtended;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The track-booking-window slice, transcribed from the event model: one case per model test. */
class TrackBookingWindowTest {

    private InMemoryBookingWindowRepository repository;
    private BookingWindowProjection projection;

    @BeforeEach
    void setUp() {
        repository = new InMemoryBookingWindowRepository();
        projection = new BookingWindowProjection(repository);
    }

    @Test
    void holdsTheWeekThatWasExtended() {
        projection.on(extended("2026-10-12", "2027-04-10"));

        assertThat(repository.current()).contains(window("2026-10-12", "2027-04-10"));
    }

    @Test
    void movesForwardWithEachNewWeek() {
        projection.on(extended("2026-10-12", "2027-04-10"));
        projection.on(extended("2026-10-19", "2027-04-17"));

        assertThat(repository.current()).contains(window("2026-10-19", "2027-04-17"));
    }

    @Test
    void neverMovesBackwards() {
        projection.on(extended("2026-10-19", "2027-04-17"));
        projection.on(extended("2026-10-12", "2027-04-10"));

        assertThat(repository.current()).contains(window("2026-10-19", "2027-04-17"));
    }

    @Test
    void noWindowBeforeTheFirstWeek() {
        assertThat(repository.current()).isEqualTo(Optional.empty());
    }

    private static BookingWindowExtended extended(String weekOf, String requiredThrough) {
        return new BookingWindowExtended(LocalDate.parse(weekOf), LocalDate.parse(requiredThrough));
    }

    private static BookingWindow window(String weekOf, String requiredThrough) {
        return new BookingWindow(LocalDate.parse(weekOf), LocalDate.parse(requiredThrough));
    }
}
