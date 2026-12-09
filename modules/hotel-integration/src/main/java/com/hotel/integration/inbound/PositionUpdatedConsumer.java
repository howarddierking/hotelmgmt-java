package com.hotel.integration.inbound;

import com.hotel.core.hotelproximitytranslator.PositionUpdated;
import com.hotel.core.hotelproximitytranslator.PositionUpdatedTranslation;
import com.hotel.core.shared.DomainRuleViolatedException;
import com.hotel.integration.IntegrationSettings;
import com.hotel.integration.contracts.IntegrationTopics;
import com.hotel.integration.contracts.PositionUpdatedV1;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Consumes guests' positions from {@link IntegrationTopics#POSITION_UPDATED_V1} and hands each to
 * the Hotel Proximity Translator as the external Position Updated.
 *
 * <p>Inbound integration never writes events: the message becomes a command, and the domain decides
 * whether it changes anything. Most don't, since a position feed repeats itself.
 *
 * <p><strong>Duplicates are harmless</strong>, which Kafka's at-least-once delivery needs: a repeated
 * position doesn't change where the guest is, so the translator emits nothing for it. No
 * deduplication table is needed.
 *
 * <p>Three kinds of failure, handled differently. A message that isn't a valid contract can never
 * succeed, so it is logged and skipped. A refusal from the domain is a definite answer, so it is
 * logged and skipped. Anything else is trouble with the infrastructure: the consumer goes back to
 * that message and tries again after a pause, so nothing is lost or skipped.
 */
public class PositionUpdatedConsumer implements AutoCloseable {

    private static final Logger logger = LoggerFactory.getLogger(PositionUpdatedConsumer.class);
    private static final Duration POLL_TIMEOUT = Duration.ofMillis(500);
    private static final Duration RETRY_PAUSE = Duration.ofSeconds(2);

    private final IntegrationSettings settings;
    private final PositionUpdatedTranslation translation;
    private final JsonMapper jsonMapper;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile KafkaConsumer<String, String> consumer;
    private volatile Thread thread;

    public PositionUpdatedConsumer(IntegrationSettings settings, PositionUpdatedTranslation translation, JsonMapper jsonMapper) {
        this.settings = settings;
        this.translation = translation;
        this.jsonMapper = jsonMapper;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        ensureTopic();
        consumer = new KafkaConsumer<>(consumerProperties());
        consumer.subscribe(List.of(IntegrationTopics.POSITION_UPDATED_V1));
        thread = Thread.ofPlatform().name("integration-positions").start(this::pollLoop);
        logger.info("Consuming guest positions from {}", IntegrationTopics.POSITION_UPDATED_V1);
    }

    private void pollLoop() {
        try {
            while (running.get()) {
                var records = consumer.poll(POLL_TIMEOUT);
                boolean failed = false;
                for (ConsumerRecord<String, String> record : records) {
                    if (!handle(record)) {
                        // Go back to the failed message so the next poll redelivers it, and pause
                        // rather than spin against infrastructure that is down.
                        consumer.seek(new TopicPartition(record.topic(), record.partition()), record.offset());
                        failed = true;
                        break;
                    }
                }
                if (!records.isEmpty()) {
                    // Commits what was handled: after a failure, the seek above has moved the
                    // position back, so the failed message is not committed.
                    consumer.commitSync();
                }
                if (failed) {
                    Thread.sleep(RETRY_PAUSE);
                }
            }
        } catch (WakeupException e) {
            if (running.get()) {
                throw e;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            consumer.close();
            logger.info("Position consumer stopped");
        }
    }

    /** True when the message is done with, handled or skipped; false when it should be tried again. */
    private boolean handle(ConsumerRecord<String, String> record) {
        PositionUpdated position;
        try {
            var message = jsonMapper.readValue(record.value(), PositionUpdatedV1.class);
            position = new PositionUpdated(message.email(), required(message.latitude(), "latitude"),
                    required(message.longitude(), "longitude"), message.timestamp());
        } catch (JacksonException | IllegalArgumentException e) {
            logger.warn("Skipping malformed position at {}-{}@{}: {}",
                    record.topic(), record.partition(), record.offset(), e.getMessage());
            return true;
        }
        try {
            translation.on(position);
            return true;
        } catch (RuntimeException e) {
            if (DomainRuleViolatedException.violationOf(e) != null) {
                logger.warn("Position at offset {} refused: {}", record.offset(), e.getMessage());
                return true;
            }
            logger.error("Failed to handle position at {}-{}@{}; retrying",
                    record.topic(), record.partition(), record.offset(), e);
            return false;
        }
    }

    private static double required(Double value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    /** Creates the topic if it doesn't exist, so a fresh broker needs no manual step. */
    private void ensureTopic() {
        var props = new Properties();
        props.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, settings.bootstrapServers());
        try (Admin admin = Admin.create(props)) {
            admin.createTopics(List.of(new NewTopic(IntegrationTopics.POSITION_UPDATED_V1, 1, (short) 1))).all().get();
            logger.info("Created topic {}", IntegrationTopics.POSITION_UPDATED_V1);
        } catch (ExecutionException e) {
            if (!(e.getCause() instanceof TopicExistsException)) {
                logger.warn("Could not create topic {}; the consumer will wait for it", IntegrationTopics.POSITION_UPDATED_V1, e);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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
