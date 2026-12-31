package com.solidariaplus.tellertreasury.vaultreconciliation.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;

/**
 * A failed record is retried after 1, 2, 5 and 15 minutes and then goes to
 * {@code <topic>.vault-reconciliation.dlt} (ADR-049). An invalid one goes there at once.
 */
@Configuration
public class KafkaConsumerConfig {

    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaOperations<Object, Object> template,
            @Value("${solidaria.vault.kafka.retry-intervals-ms:60000,120000,300000,900000}") long[] intervalsMs) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                template, (record, exception) -> new TopicPartition(record.topic() + ".vault-reconciliation.dlt", -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new IntervalsBackOff(intervalsMs));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    /** One retry after each interval, then stop. */
    static final class IntervalsBackOff implements BackOff {

        private final long[] intervalsMs;

        IntervalsBackOff(long[] intervalsMs) {
            this.intervalsMs = intervalsMs.clone();
        }

        @Override
        public BackOffExecution start() {
            return new BackOffExecution() {
                private int next;

                @Override
                public long nextBackOff() {
                    return next < intervalsMs.length ? intervalsMs[next++] : STOP;
                }
            };
        }
    }
}
