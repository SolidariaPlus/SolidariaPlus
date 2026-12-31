package com.solidariaplus.tellertreasury.vaultreconciliation;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.kafka.KafkaContainer;

/** One broker for every test that needs it: cached contexts share the database, so they must share the broker. */
abstract class KafkaIntegrationTest extends IntegrationTest {

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        KAFKA.start();
    }
}
