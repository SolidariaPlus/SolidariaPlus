package com.solidariaplus.tellertreasury.vaultreconciliation.messaging;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.OutboxService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Publishes the outbox to Kafka. */
@Component
public class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxService outbox;
    private final KafkaTemplate<Object, Object> kafka;
    private final int batchSize;

    public OutboxRelay(
            OutboxService outbox,
            KafkaTemplate<Object, Object> kafka,
            @Value("${solidaria.vault.outbox.batch-size:100}") int batchSize) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${solidaria.vault.outbox.interval-ms:200}")
    void relay() {
        try {
            outbox.publishPending(batchSize, this::send);
        } catch (RuntimeException e) {
            LOG.warn("The outbox relay failed; it retries on the next tick", e);
        }
    }

    private boolean send(OutboxService.Pending event) {
        try {
            kafka.send(new ProducerRecord<>(event.topic(), event.key(), event.payload()))
                    .get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            LOG.warn("Kafka did not confirm outbox event {}; it stays pending", event.eventId(), e);
            return false;
        }
    }
}
