package com.hotel.core.sendfolio;

import com.hotel.core.shared.Require;
import org.axonframework.modelling.annotation.TargetEntityId;

import java.util.UUID;

/** Record that a settled folio was emailed to the guest. Issued by the Folio Mailer once the email gateway accepts it. */
public record RecordFolioSent(UUID bookingId, String email, String messageId) {

    public RecordFolioSent {
        bookingId = Require.present(bookingId, "bookingId");
        email = Require.text(email, "email");
        messageId = Require.text(messageId, "messageId");
    }

    @TargetEntityId
    private FolioToSend targetFolio() {
        return new FolioToSend(bookingId);
    }
}
