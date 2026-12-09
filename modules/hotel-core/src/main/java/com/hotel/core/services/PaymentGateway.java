package com.hotel.core.services;

import com.hotel.core.shared.Require;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Port for the model's Payment Gateway, a request/reply service outside the hotel.
 *
 * <p>One method per call the model's slices make, each named for the call and taking the request
 * and reply fields the model declares. The fifth call, Tokenize Card, is made by the guest's
 * browser straight to the gateway, so the hotel's system never sees card details and never makes
 * that call. It isn't here.
 *
 * <p>Like a read-model port, this is declared by the domain and bound by the composition root.
 * Slice tests bind a stub that answers with the model's {@code response[...]} givens and fails if
 * a call is made that the test gave no response for (TR-6). Which calls a decision makes, and in
 * what order, is the domain's business; how they reach the gateway is not.
 *
 * <p>Every call here has an effect outside the hotel, so a decision that makes one and then fails
 * to append must undo it (INV-11).
 */
public interface PaymentGateway {

    /** Book Room: place an authorization hold of {@code amount} on the card. */
    AuthorizeHold.Reply authorizeHold(AuthorizeHold request);

    /** Book Room, only when the booking can't be saved after the hold was placed: release the hold. */
    VoidHold.Reply voidHold(VoidHold request);

    /** Settle Folio: collect {@code amount} of the hold. Capturing less than the hold releases the rest. */
    CaptureHold.Reply captureHold(CaptureHold request);

    /** Settle Folio: charge {@code amount} to the card, for charges beyond the hold. */
    ChargeCard.Reply chargeCard(ChargeCard request);

    record AuthorizeHold(String cardToken, BigDecimal amount) {
        public AuthorizeHold {
            cardToken = Require.text(cardToken, "cardToken");
            amount = Require.present(amount, "amount");
        }

        /** {@code authorizationId} when approved; {@code declineReason} when not. */
        public record Reply(boolean approved, @Nullable String authorizationId, @Nullable String declineReason) {
        }
    }

    record VoidHold(String authorizationId) {
        public VoidHold {
            authorizationId = Require.text(authorizationId, "authorizationId");
        }

        public record Reply(boolean approved) {
        }
    }

    record CaptureHold(String authorizationId, BigDecimal amount) {
        public CaptureHold {
            authorizationId = Require.text(authorizationId, "authorizationId");
            amount = Require.present(amount, "amount");
        }

        public record Reply(boolean approved, @Nullable String declineReason) {
        }
    }

    record ChargeCard(String cardToken, BigDecimal amount) {
        public ChargeCard {
            cardToken = Require.text(cardToken, "cardToken");
            amount = Require.present(amount, "amount");
        }

        public record Reply(boolean approved, @Nullable String declineReason) {
        }
    }
}
