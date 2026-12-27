package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.outbox;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes the pending rows. They are locked with {@code SKIP LOCKED}, so replicas do not collide, and marked only
 * after Kafka confirms them: an event can be repeated after a crash but never lost.
 */
@Component
@OutboundAdapter
public class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<Object, Object> kafka;
    private final TransactionTemplate transaction;
    private final JsonMapper mapper;
    private final int batchSize;

    public OutboxRelay(
            JdbcClient jdbc,
            KafkaTemplate<Object, Object> kafka,
            PlatformTransactionManager transactionManager,
            JsonMapper mapper,
            @Value("${solidaria.teller.outbox.batch-size:100}") int batchSize) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
        this.mapper = mapper;
        this.batchSize = batchSize;
    }

    private record Pending(UUID eventId, String topic, String key, String payload) {}

    @Scheduled(fixedDelayString = "${solidaria.teller.outbox.interval-ms:200}")
    void relay() {
        try {
            transaction.executeWithoutResult(status -> publish(lockPending()));
        } catch (RuntimeException e) {
            LOG.warn("The outbox relay failed; it retries on the next tick", e);
        }
    }

    /** Stops at the first failure to keep the order of the rows. */
    private void publish(List<Pending> rows) {
        for (Pending row : rows) {
            if (!send(row)) {
                return;
            }
            jdbc.sql("UPDATE outbox SET published_at = now() WHERE event_id = :id")
                    .param("id", row.eventId())
                    .update();
        }
    }

    private List<Pending> lockPending() {
        return jdbc.sql("""
                        SELECT event_id, topic, event_key, payload::text AS event FROM outbox
                        WHERE published_at IS NULL
                        ORDER BY occurred_at, event_id LIMIT :limit FOR UPDATE SKIP LOCKED
                        """)
                .param("limit", batchSize)
                .query((row, index) -> new Pending(
                        row.getObject("event_id", UUID.class),
                        row.getString("topic"),
                        row.getString("event_key"),
                        row.getString("event")))
                .list();
    }

    private boolean send(Pending row) {
        ProducerRecord<Object, Object> record = new ProducerRecord<>(row.topic(), row.key(), row.payload());
        String traceparent = mapper.readTree(row.payload()).path("traceparent").asString("");
        if (!traceparent.isEmpty()) {
            record.headers().add("traceparent", traceparent.getBytes(StandardCharsets.UTF_8));
        }
        try {
            kafka.send(record).get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            LOG.warn("Kafka did not confirm outbox event {}; it stays pending", row.eventId(), e);
            return false;
        }
    }
}
