package com.solidariaplus.tellertreasury.vaultreconciliation.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.util.backoff.BackOffExecution;

class KafkaConsumerConfigTest {

    @Test
    void retriesOnceAfterEachIntervalAndThenStops() {
        var backOff = new KafkaConsumerConfig.IntervalsBackOff(new long[] {60_000, 120_000});

        BackOffExecution first = backOff.start();
        assertThat(first.nextBackOff()).isEqualTo(60_000);
        assertThat(first.nextBackOff()).isEqualTo(120_000);
        assertThat(first.nextBackOff()).isEqualTo(BackOffExecution.STOP);

        // Each failed record starts its own sequence
        assertThat(backOff.start().nextBackOff()).isEqualTo(60_000);
    }
}
