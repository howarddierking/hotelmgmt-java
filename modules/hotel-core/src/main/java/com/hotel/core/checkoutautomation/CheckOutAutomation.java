package com.hotel.core.checkoutautomation;

import com.hotel.core.shared.CheckoutTime;
import com.hotel.core.trackguestpresence.GuestRosterEntry;
import com.hotel.core.trackguestpresence.GuestRosterRepository;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * The Automation: checks out guests who have left once their stay is over.
 *
 * <p>A row of the Guest Roster is due when the guest is away and it is at least an hour past the
 * row's {@code checkOutBy}. The model asks for a look at each row when it changes and an hour after
 * its {@code checkOutBy}; a sweep at a short interval gives both, the same way the Availability
 * Maintainer runs. {@code hotel-app} decides how often {@link #sweep()} runs. The command decides
 * from the events, so a sweep that reads a stale roster does no harm.
 */
public final class CheckOutAutomation {

    private final GuestRosterRepository roster;
    private final CommandGateway commandGateway;
    private final Clock clock;

    public CheckOutAutomation(GuestRosterRepository roster, CommandGateway commandGateway, Clock clock) {
        this.roster = roster;
        this.commandGateway = commandGateway;
        this.clock = clock;
    }

    /** Checks out every guest who is due. Returns how many commands it issued. */
    public int sweep() {
        List<CheckOutDepartedGuest> due = due(roster.all(), clock.instant());
        due.forEach(commandGateway::sendAndWait);
        return due.size();
    }

    /** The rule, apart from the reading and dispatching, so the model's automation tests can state it directly. */
    static List<CheckOutDepartedGuest> due(List<GuestRosterEntry> rows, Instant now) {
        return rows.stream()
                   .filter(row -> !row.isPresent())
                   .filter(row -> !now.isBefore(row.checkOutBy().plus(CheckoutTime.GRACE)))
                   .map(row -> new CheckOutDepartedGuest(row.bookingId(), row.email()))
                   .toList();
    }
}
