package com.hotel.core.rollavailability;

import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonEntry;
import com.hotel.core.trackavailabilityhorizon.AvailabilityHorizonRepository;
import com.hotel.core.trackbookingwindow.BookingWindow;
import com.hotel.core.trackbookingwindow.BookingWindowRepository;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.util.List;
import java.util.Optional;

/**
 * The Automation: keeps every room seeded across the booking window.
 *
 * <p>It runs as a sweep, not in response to events. The two read models it reads update
 * asynchronously, so an automation triggered by the same events could look before they caught up
 * and miss a room. A sweep reads whatever they hold now and acts on it. Anything it misses, the
 * next sweep sees, and Roll Availability is harmless to repeat. {@code hotel-app} decides how often
 * {@link #sweep()} runs.
 *
 * <p>It reads the read models through their ports rather than the query bus, so an idle sweep
 * leaves no trace (INV-10). Only a sweep that rolls something does.
 */
public final class AvailabilityMaintainer {

    private final BookingWindowRepository bookingWindow;
    private final AvailabilityHorizonRepository horizon;
    private final CommandGateway commandGateway;

    public AvailabilityMaintainer(BookingWindowRepository bookingWindow,
                                  AvailabilityHorizonRepository horizon,
                                  CommandGateway commandGateway) {
        this.bookingWindow = bookingWindow;
        this.horizon = horizon;
        this.commandGateway = commandGateway;
    }

    /** Rolls every room that is behind the window. Returns how many rolls it issued. */
    public int sweep() {
        List<RollAvailability> rolls = rollsNeeded(bookingWindow.current(), horizon.all());
        rolls.forEach(commandGateway::sendAndWait);
        return rolls.size();
    }

    /**
     * The rule, separated from the reading and dispatching so the model's automation tests can
     * state it directly: each room behind the window is rolled, with its type, capacity and nightly
     * rate, from the window's weekOf through
     * its requiredThrough, and with no window nothing is.
     */
    static List<RollAvailability> rollsNeeded(Optional<BookingWindow> window, List<AvailabilityHorizonEntry> rooms) {
        if (window.isEmpty()) {
            return List.of();
        }
        BookingWindow current = window.get();
        return rooms.stream()
                    .filter(room -> room.isBehind(current.requiredThrough()))
                    .map(room -> new RollAvailability(
                            room.roomNumber(), room.roomType(), room.capacity(), room.nightlyRate(),
                            current.weekOf(), current.requiredThrough()))
                    .toList();
    }
}
