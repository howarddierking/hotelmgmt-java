package com.hotel.integration.outbound;

import com.hotel.core.room.events.RoomRegistered;
import com.hotel.integration.contracts.IntegrationTopics;
import com.hotel.integration.contracts.RoomRegisteredV1;
import org.axonframework.messaging.core.annotation.SequencingPolicy;
import org.axonframework.messaging.core.sequencing.PropertySequencingPolicy;
import org.axonframework.messaging.eventhandling.annotation.EventHandler;

/**
 * Translates internal domain events into published integration contracts.
 *
 * <p>Runs inside its own streaming event processor with its own tracking token, so the
 * outside world can fall behind, be replayed, or be switched off entirely without affecting
 * the read models. Delivery is at-least-once: if the broker is unreachable the publish
 * throws, the token is not advanced, and the event is retried — so consumers must tolerate
 * duplicates.
 *
 * <p>Only add an event here when the outside world genuinely needs it. Every event exported
 * becomes a contract that is expensive to withdraw.
 */
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomId"})
public class RoomIntegrationEventTranslator {

    private final IntegrationEventPublisher publisher;

    public RoomIntegrationEventTranslator(IntegrationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @EventHandler
    void on(RoomRegistered event) {
        publisher.publish(
                IntegrationTopics.ROOMS_OUTBOUND,
                event.roomId().raw(),
                new RoomRegisteredV1(
                        event.roomId().raw(),
                        event.roomNumber(),
                        event.roomType().name(),
                        event.capacity()
                )
        );
    }
}
