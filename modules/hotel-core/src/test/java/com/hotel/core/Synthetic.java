package com.hotel.core;

import com.hotel.core.events.CheckedIn;
import com.hotel.core.events.CheckedOut;
import com.hotel.core.events.RoomBooked;
import com.hotel.core.shared.DomainRuleViolatedException;
import org.axonframework.test.fixture.AxonTestFixture;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The obviously-synthetic values the newer slice tests fill omitted fields with (TR-4), and the
 * model's placeholder booking ids. No assertion turns on a synthetic value.
 */
public final class Synthetic {

    public static final UUID BK_001 = UUID.fromString("00000000-0000-0000-0000-00000000b001");
    public static final UUID BK_002 = UUID.fromString("00000000-0000-0000-0000-00000000b002");
    public static final UUID BK_003 = UUID.fromString("00000000-0000-0000-0000-00000000b003");
    public static final UUID BK_404 = UUID.fromString("00000000-0000-0000-0000-00000000b404");

    public static final String EMAIL = "synthetic@example.invalid";
    public static final String NAME = "Synthetic Guest";
    public static final int ROOM = 999;
    public static final LocalDate CHECK_IN = LocalDate.parse("2026-01-01");
    public static final LocalDate CHECK_OUT = LocalDate.parse("2026-01-02");
    public static final Instant INSTANT = Instant.parse("2026-01-01T00:00:00Z");
    public static final String CARD = "tok-synthetic";
    public static final String AUTHORIZATION = "auth-synthetic";
    public static final BigDecimal MONEY = new BigDecimal("100.00");
    public static final String CLEANER = "Synthetic Cleaner";

    /** A Room Booked with every field the caller doesn't name filled synthetically. */
    public static RoomBooked booked(UUID bookingId, int roomNumber, String email, LocalDate checkIn, LocalDate checkOut) {
        return new RoomBooked(bookingId, roomNumber, email, checkIn, checkOut, CARD, MONEY, MONEY, MONEY,
                AUTHORIZATION, INSTANT);
    }

    public static CheckedIn checkedIn(UUID bookingId, String email) {
        return new CheckedIn(bookingId, email, NAME, ROOM, CHECK_OUT, INSTANT);
    }

    public static CheckedOut checkedOut(UUID bookingId, int roomNumber, String email) {
        return new CheckedOut(bookingId, roomNumber, email, CHECK_OUT, INSTANT);
    }

    public static LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    public static Instant instant(String text) {
        return Instant.parse(text);
    }

    /** The model's {@code clock["Now"]} as a fixed clock in UTC, the zone the model's tests take. */
    public static Clock now(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    public static Consumer<Throwable> refusedWith(String code) {
        return exception -> assertThat(DomainRuleViolatedException.violationOf(exception))
                .isNotNull()
                .extracting(violation -> violation.code())
                .isEqualTo(code);
    }

    /** Stops a fixture that may not have been built. */
    public static void stop(AxonTestFixture fixture) {
        if (fixture != null) {
            fixture.stop();
        }
    }

    private Synthetic() {
    }
}
