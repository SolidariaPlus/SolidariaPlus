package com.solidaria.savings.support;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * For the {@code @SpringBootTest} classes: a PostgreSQL database of their own (Flyway migrates it on start-up) and no
 * Kafka, RabbitMQ or outbox relay threads, since those tests need no broker.
 */
public class TestInfrastructureInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String[] database = SavingsTestContext.newDatabase();
        TestPropertyValues.of(
                        "spring.datasource.url=" + database[0],
                        "spring.datasource.username=" + database[1],
                        "spring.datasource.password=" + database[2],
                        // Several cached contexts live in one JVM, and 9090 is often taken on a developer machine
                        "spring.grpc.server.port=0",
                        "spring.kafka.listener.auto-startup=false",
                        "spring.rabbitmq.listener.simple.auto-startup=false",
                        "savings.outbox.relay.enabled=false",
                        // No AWS in the tests: the clients of Secrets Manager and Parameter Store need a region
                        "spring.cloud.aws.parameterstore.enabled=false",
                        "spring.cloud.aws.secretsmanager.enabled=false")
                .applyTo(context);
    }
}
