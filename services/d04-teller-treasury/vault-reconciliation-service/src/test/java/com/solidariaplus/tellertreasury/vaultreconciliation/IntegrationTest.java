package com.solidariaplus.tellertreasury.vaultreconciliation;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL for every test that starts the application. */
@TestPropertySource(
        properties = {
            "spring.flyway.locations=classpath:db/migration,classpath:db/seed",
            "spring.kafka.listener.auto-startup=false",
            // Nothing listens there: a test that needs MS-08 starts its own fake
            "solidaria.vault.teller-transactions.url=http://localhost:1/graphql"
        })
abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    static {
        POSTGRES.start();
    }
}
