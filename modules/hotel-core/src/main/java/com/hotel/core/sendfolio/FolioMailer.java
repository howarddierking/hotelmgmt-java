package com.hotel.core.sendfolio;

import com.hotel.core.services.EmailGateway;
import com.hotel.core.trackfolio.Folio;
import com.hotel.core.trackfolio.FolioRepository;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;

import java.util.ArrayList;
import java.util.List;

/**
 * The Automation: emails each settled folio to its guest, then records that it did.
 *
 * <p>A sweep over the Folio read model. For each folio at {@code Settled} it builds the email from
 * the folio row and sends it through the email gateway, with the booking id as the idempotency key.
 * Sending comes before recording, so a mailer that stops between the two sends again on its next
 * pass, and the key keeps the guest from receiving it twice. When the gateway doesn't accept the
 * message, nothing is recorded and the folio is sent on a later pass.
 */
public final class FolioMailer {

    private final FolioRepository folios;
    private final EmailGateway emailGateway;
    private final CommandGateway commandGateway;

    public FolioMailer(FolioRepository folios, EmailGateway emailGateway, CommandGateway commandGateway) {
        this.folios = folios;
        this.emailGateway = emailGateway;
        this.commandGateway = commandGateway;
    }

    /** Sends every settled folio. Returns how many it recorded as sent. */
    public int sweep() {
        List<RecordFolioSent> sent = send(folios.withStatus(Folio.Status.SETTLED), emailGateway);
        sent.forEach(commandGateway::sendAndWait);
        return sent.size();
    }

    /**
     * The rule, apart from the reading and dispatching, so the model's automation tests can state it
     * directly: each settled folio is emailed, and each email the gateway accepts becomes a Record
     * Folio Sent. Folios at any other status are left alone.
     */
    static List<RecordFolioSent> send(List<Folio> folios, EmailGateway gateway) {
        var recorded = new ArrayList<RecordFolioSent>();
        for (Folio folio : folios) {
            if (!Folio.Status.SETTLED.equals(folio.status())) {
                continue;
            }
            var reply = gateway.sendEmail(FolioEmail.of(folio));
            if (reply.accepted() && reply.messageId() != null) {
                recorded.add(new RecordFolioSent(folio.bookingId(), folio.email(), reply.messageId()));
            }
        }
        return recorded;
    }
}
