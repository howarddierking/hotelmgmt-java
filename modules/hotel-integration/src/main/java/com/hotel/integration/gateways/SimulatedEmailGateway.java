package com.hotel.integration.gateways;

import com.hotel.core.services.EmailGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stands in for the Email Gateway when running locally: it writes each email to the log instead of
 * sending it, and accepts it.
 *
 * <p>It honours the idempotency key the way a real gateway would: a second send with the same key
 * returns the first message's id and logs nothing new. The keys are kept in memory, so a restart
 * forgets them.
 */
public final class SimulatedEmailGateway implements EmailGateway {

    private static final Logger logger = LoggerFactory.getLogger(SimulatedEmailGateway.class);

    private final Map<UUID, String> sent = new ConcurrentHashMap<>();

    @Override
    public SendEmail.Reply sendEmail(SendEmail request) {
        String messageId = sent.computeIfAbsent(request.idempotencyKey(), key -> {
            String id = "sim-msg-" + UUID.randomUUID();
            logger.info("[simulated email gateway] {} to {}: {}\n{}", id, request.to(), request.subject(), request.body());
            return id;
        });
        return new SendEmail.Reply(true, messageId);
    }
}
