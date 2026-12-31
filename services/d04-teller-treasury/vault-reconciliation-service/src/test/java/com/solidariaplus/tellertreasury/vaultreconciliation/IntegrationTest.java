package com.solidariaplus.tellertreasury.vaultreconciliation;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL for every test that starts the application. */
@TestPropertySource(
        properties = {
            "spring.flyway.locations=classpath:db/migration,classpath:db/seed",
            "spring.kafka.listener.auto-startup=false"
        })
abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    static {
        POSTGRES.start();
    }
}
