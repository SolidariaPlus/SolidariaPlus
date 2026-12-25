package com.solidariaplus.savings.interestandcontributions.adapter.config;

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
 * A failed record is retried in place after 1, 2, 5 and 15 minutes and then goes to
 * {@code <topic>.interest-and-contributions.dlt} (ADR-049). One that can never succeed goes there at once.
 */
@Configuration
@InboundAdapter
public class KafkaConsumerConfig {

    @Bean
    DefaultErrorHandler kafkaErrorHandler(
            KafkaOperations<Object, Object> template,
            @Value("${solidaria.contributions.kafka.retry-intervals-ms:60000,120000,300000,900000}")
                    long[] intervalsMs) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                template,
                (record, exception) -> new TopicPartition(record.topic() + ".interest-and-contributions.dlt", -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new IntervalsBackOff(intervalsMs));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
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
