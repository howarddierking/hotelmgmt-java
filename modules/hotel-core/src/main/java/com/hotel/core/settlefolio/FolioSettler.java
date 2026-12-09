package com.hotel.core.settlefolio;

import com.hotel.core.trackfolio.Folio;
import com.hotel.core.trackfolio.FolioRepository;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.util.List;

/**
 * The Automation: settles each folio once its guest has checked out.
 *
 * <p>A sweep over the Folio read model, the same way the Availability Maintainer runs: every folio at
 * {@code Checked out} gets a Settle Folio. The command decides from the events, so a folio that a
 * stale read model still shows as due is left alone when it is already settled.
 */
public final class FolioSettler {

    private final FolioRepository folios;
    private final CommandGateway commandGateway;

    public FolioSettler(FolioRepository folios, CommandGateway commandGateway) {
        this.folios = folios;
        this.commandGateway = commandGateway;
    }

    /** Settles every folio that is due. Returns how many commands it issued. */
    public int sweep() {
        List<SettleFolio> due = due(folios.withStatus(Folio.Status.CHECKED_OUT));
        due.forEach(commandGateway::sendAndWait);
        return due.size();
    }

    /** The rule, apart from the reading and dispatching: every folio at {@code Checked out}, and no other. */
    static List<SettleFolio> due(List<Folio> folios) {
        return folios.stream()
                     .filter(folio -> Folio.Status.CHECKED_OUT.equals(folio.status()))
                     .map(folio -> new SettleFolio(folio.bookingId()))
                     .toList();
    }
}
