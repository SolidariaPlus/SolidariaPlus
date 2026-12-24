package com.solidaria.savings.adapter.config;

import com.solidaria.savings.application.exception.SavingsApplicationException;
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
 * Retry policy of every Kafka consumer (ADR-049). A failed record is retried in place, which keeps the order of the
 * partition, after 1, 2, 5 and 15 minutes; if the fifth attempt fails too, it goes to
 * {@code <topic>.core-savings.dlt}. A record that can never succeed (malformed, or rejected for a business reason)
 * goes to the dead-letter topic at once.
 */
@Configuration
public class KafkaConsumerConfig {

    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaOperations<Object, Object> template,
            @Value("${savings.kafka.retry-intervals-ms:60000,120000,300000,900000}") long[] intervalsMs) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                template, (record, exception) -> new TopicPartition(record.topic() + ".core-savings.dlt", -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new IntervalsBackOff(intervalsMs));
        handler.addNotRetryableExceptions(IllegalArgumentException.class, SavingsApplicationException.class);
        return handler;
    }

    /** One retry after each interval, then stop. */
    record IntervalsBackOff(long[] intervalsMs) implements BackOff {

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
