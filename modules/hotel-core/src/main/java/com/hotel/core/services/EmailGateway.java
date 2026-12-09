package com.hotel.core.services;

import com.hotel.core.shared.Require;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Port for the model's Email Gateway, a request/reply service outside the hotel.
 *
 * <p>The Folio Mailer is its only caller. The idempotency key makes a repeated send harmless: a
 * mailer that stops between sending and recording sends again on its next pass, and the gateway
 * doesn't email the guest twice.
 */
public interface EmailGateway {

    SendEmail.Reply sendEmail(SendEmail request);

    record SendEmail(String to, String subject, String body, UUID idempotencyKey) {
        public SendEmail {
            to = Require.text(to, "to");
            subject = Require.text(subject, "subject");
            body = Require.text(body, "body");
            idempotencyKey = Require.present(idempotencyKey, "idempotencyKey");
        }

        /** {@code messageId} when accepted. */
        public record Reply(boolean accepted, @Nullable String messageId) {
        }
    }
}
