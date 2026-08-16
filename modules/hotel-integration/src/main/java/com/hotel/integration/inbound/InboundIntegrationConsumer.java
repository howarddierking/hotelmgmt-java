package com.hotel.integration.inbound;

import com.hotel.core.room.RoomType;
import com.hotel.core.room.write.registerroom.RegisterRoom;
import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.core.shared.ids.RoomId;
import com.hotel.integration.IntegrationSettings;
import com.hotel.integration.contracts.IntegrationTopics;
import com.hotel.integration.contracts.RegisterRoomRequestedV1;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.axonframework.messaging.commandhandling.gateway.CommandGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Consumes external messages and turns them into commands.
 *
 * <p>Inbound integration is the mirror image of outbound: an external system's message is
 * translated into a domain <em>command</em>, which the domain is free to reject. Nothing from
 * outside is ever written straight into the event store.
 *
 * <p><strong>Idempotency.</strong> Kafka delivers at-least-once, so this consumer will see
 * duplicates after any rebalance or restart. There is no dedup table here on purpose — the
 * domain rule already handles it. A repeated {@code RegisterRoom} fails its DCB consistency
 * check with {@link DomainRuleViolatedException}, which is treated as "already applied" and
 * the offset is committed. Designing commands so that replaying them is safe is cheaper and
 * more reliable than bolting deduplication onto the transport.
 */
public class InboundIntegrationConsumer implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(InboundIntegrationConsumer.class);
    private static final Duration POLL_TIMEOUT = Duration.ofMillis(500);

    private final IntegrationSettings settings;
    private final CommandGateway commandGateway;
    private final JsonMapper jsonMapper;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile KafkaConsumer<String, String> consumer;
    private volatile Thread thread;

    public InboundIntegrationConsumer(
            IntegrationSettings settings,
            CommandGateway commandGateway,
            JsonMapper jsonMapper
    ) {
        this.settings = settings;
        this.commandGateway = commandGateway;
        this.jsonMapper = jsonMapper;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        consumer = new KafkaConsumer<>(consumerProperties());
        consumer.subscribe(List.of(IntegrationTopics.ROOM_REGISTRATIONS_INBOUND));

        thread = Thread.ofPlatform()
                       .name("integration-inbound")
                       .start(this::pollLoop);
        logger.info("Inbound integration consumer subscribed to {}",
                    IntegrationTopics.ROOM_REGISTRATIONS_INBOUND);
    }

    private void pollLoop() {
        try {
            while (running.get()) {
                var records = consumer.poll(POLL_TIMEOUT);
                records.forEach(this::handleSafely);
                if (!records.isEmpty()) {
                    // Commit only after the batch has been dispatched, so a crash re-delivers
                    // rather than silently skips.
                    consumer.commitSync();
                }
            }
        } catch (WakeupException e) {
            if (running.get()) {
                throw e;
            }
        } finally {
            consumer.close();
            logger.info("Inbound integration consumer stopped");
        }
    }

    private void handleSafely(ConsumerRecord<String, String> record) {
        try {
            handle(record);
        } catch (Exception e) {
            if (DomainRuleViolatedException.violationOf(e) != null) {
                // The domain refused it. That is a definitive answer, not a transient fault —
                // retrying would loop forever, so log and move on.
                logger.warn("Rejected inbound message from {} offset {}: {}",
                            record.topic(), record.offset(), e.getMessage());
                return;
            }
            // Anything else is infrastructure trouble. Rethrowing prevents the offset commit
            // so the message is redelivered.
            throw e;
        }
    }

    private void handle(ConsumerRecord<String, String> record) {
        var request = jsonMapper.readValue(record.value(), RegisterRoomRequestedV1.class);
        commandGateway.sendAndWait(new RegisterRoom(
                RoomId.random(),
                request.roomNumber(),
                RoomType.valueOf(request.roomType()),
                request.capacity()
        ));
        logger.info("Registered room {} from inbound message at offset {}",
                    request.roomNumber(), record.offset());
    }

    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        if (consumer != null) {
            consumer.wakeup();
        }
        if (thread != null) {
            try {
                thread.join(Duration.ofSeconds(5));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private Properties consumerProperties() {
        var props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, settings.bootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, settings.consumerGroupId());
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        return props;
    }
}
