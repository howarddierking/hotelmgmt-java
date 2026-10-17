package com.hotel.core.trackbookingwindow;

import java.util.Optional;

/**
 * Port for the Booking Window read model. It holds a single value, not a row per week.
 *
 * <p>Read directly by the Availability Maintainer in {@code roll_availability}: the model draws the
 * read model into the automation, and this port is that edge.
 */
public interface BookingWindowRepository {

    /** Empty until the first week is extended. */
    Optional<BookingWindow> current();

    /**
     * Makes {@code window} the current one if its week is later than the current week's, and
     * otherwise leaves the current one alone. That is both the model's "never moves backwards" and
     * what makes redelivery harmless.
     */
    void advanceTo(BookingWindow window);
}
