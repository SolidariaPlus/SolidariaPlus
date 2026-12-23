package com.solidaria.savings.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.adapter.output.outbox.OutboxRelayScheduler;
import com.solidaria.savings.application.AccountOpenedDto;
import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.LimitBreachPreventedDto;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.support.KafkaTestSupport;
import com.solidaria.savings.support.SavingsTestContext;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

/** What the outbox relay really puts on Kafka, checked against the AsyncAPI contract of this service. */
@Tag("contract")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProducedEventContractTest {

    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");

    @Configuration
    static class KafkaConfig {
        @Bean
        KafkaTemplate<String, String> kafkaTemplate() {
            return KafkaTestSupport.template();
        }
    }

    private final AsyncApiContract contract = AsyncApiContract.of("core-savings");
    private SavingsTestContext ctx;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start(Map.of("savings.outbox.relay.enabled", "true"), KafkaConfig.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    static List<Object[]> events() {
        String id = UUID.randomUUID().toString();
        return List.of(
                new Object[] {
                    "AccountOpenedEvent", "core-savings.events", new AccountOpenedDto(id, "member-1", "USD", NOW)
                },
                new Object[] {
                    "MovementRecordedEvent",
                    "core-savings.events",
                    new MovementRecordedDto(
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                            "member-1",
                            MoneyCents.of(500),
                            "USD",
                            "DEPOSIT",
                            "key-1",
                            NOW)
                },
                new Object[] {
                    "LimitBreachPreventedEvent",
                    "core-savings.events",
                    new LimitBreachPreventedDto(
                            UUID.randomUUID().toString(),
                            "DEPOSIT_CAP",
                            200,
                            100,
                            UUID.randomUUID().toString(),
                            NOW)
                },
                new Object[] {
                    "AuditRecordEvent",
                    "audit.records",
                    new AuditRecordDto(
                            "teller-1",
                            "ACCOUNT_CREDITED",
                            UUID.randomUUID().toString(),
                            NOW,
                            UUID.randomUUID().toString())
                });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("events")
    void publishesWhatTheContractDeclares(String schema, String topic, OutboxEvent event) {
        OutboxPort outbox = ctx.bean(OutboxPort.class);
        ctx.transaction().executeWithoutResult(status -> outbox.publish(event));
        ctx.bean(OutboxRelayScheduler.class).relayBatch();
        String eventId = ctx.jdbc()
                .sql("SELECT event_id::text FROM outbox_events WHERE correlation_id = :id")
                .param("id", event.correlationId())
                .query(String.class)
                .single();

        String message = KafkaTestSupport.consume(
                        topic,
                        Duration.ofSeconds(20),
                        records -> records.stream().anyMatch(r -> r.value().contains(eventId)))
                .stream()
                .filter(r -> r.value().contains(eventId))
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(contract.validate(schema, message)).isEmpty();
    }
}
