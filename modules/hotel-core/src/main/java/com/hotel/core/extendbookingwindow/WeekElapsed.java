package com.hotel.core.extendbookingwindow;

import com.hotel.core.shared.Require;

import java.time.LocalDate;

/**
 * The external event: a clock outside the domain reports that a week has elapsed.
 *
 * <p>Not one of the hotel's own events, so it is never stored. It exists only to be translated
 * into {@link ExtendBookingWindow}; see {@link WeekElapsedTranslation}.
 */
public record WeekElapsed(LocalDate occurredAt) {

    public WeekElapsed {
        occurredAt = Require.present(occurredAt, "occurredAt");
    }
}
