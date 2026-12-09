package com.hotel.integration.gateways;

import com.hotel.core.services.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Stands in for the Payment Gateway when running locally. Not a payment system: it moves no money
 * and keeps no state, and it is wired only because there is no real gateway yet.
 *
 * <p>The outcome is carried in the card token, which the UI's simulated card fields mint from a test
 * card number, the way real gateways publish test cards:
 *
 * <table>
 *   <tr><th>Token contains</th><th>Card</th><th>Behaviour</th></tr>
 *   <tr><td>{@code decline}</td><td>4000 0000 0000 0002</td><td>Authorize Hold is declined, so Book Room refuses with card-declined</td></tr>
 *   <tr><td>{@code settlefail}</td><td>4000 0000 0000 9995</td><td>The hold is placed, but Capture Hold and Charge Card are declined at checkout</td></tr>
 *   <tr><td>anything else</td><td>4242 4242 4242 4242</td><td>Everything is approved</td></tr>
 * </table>
 *
 * <p>Capture Hold only receives the authorization id, so the id carries the token's outcome too.
 * That keeps the simulator stateless, and a restart doesn't strand a hold placed before it.
 */
public final class SimulatedPaymentGateway implements PaymentGateway {

    private static final Logger logger = LoggerFactory.getLogger(SimulatedPaymentGateway.class);

    private static final String DECLINE = "decline";
    private static final String SETTLE_FAIL = "settlefail";

    @Override
    public AuthorizeHold.Reply authorizeHold(AuthorizeHold request) {
        if (request.cardToken().contains(DECLINE)) {
            logger.info("[simulated payment gateway] declined a hold of {}", request.amount());
            return new AuthorizeHold.Reply(false, null, "Card declined");
        }
        String outcome = request.cardToken().contains(SETTLE_FAIL) ? SETTLE_FAIL : "ok";
        String authorizationId = "sim-auth-" + outcome + "-" + UUID.randomUUID();
        logger.info("[simulated payment gateway] held {} as {}", request.amount(), authorizationId);
        return new AuthorizeHold.Reply(true, authorizationId, null);
    }

    @Override
    public VoidHold.Reply voidHold(VoidHold request) {
        logger.info("[simulated payment gateway] voided hold {}", request.authorizationId());
        return new VoidHold.Reply(true);
    }

    @Override
    public CaptureHold.Reply captureHold(CaptureHold request) {
        if (request.authorizationId().contains(SETTLE_FAIL)) {
            logger.info("[simulated payment gateway] declined capturing {} of {}", request.amount(), request.authorizationId());
            return new CaptureHold.Reply(false, "Authorization expired");
        }
        logger.info("[simulated payment gateway] captured {} of {}", request.amount(), request.authorizationId());
        return new CaptureHold.Reply(true, null);
    }

    @Override
    public ChargeCard.Reply chargeCard(ChargeCard request) {
        if (request.cardToken().contains(SETTLE_FAIL) || request.cardToken().contains(DECLINE)) {
            logger.info("[simulated payment gateway] declined a charge of {}", request.amount());
            return new ChargeCard.Reply(false, "Card declined");
        }
        logger.info("[simulated payment gateway] charged {}", request.amount());
        return new ChargeCard.Reply(true, null);
    }
}
