package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class SessionApiIntegrationTest extends GraphQlApiTest {

    @Test
    void opensASessionWithCashFromTheVault() throws Exception {
        long before = vaultBalance();

        JsonNode session =
                open("opener", "{valueCents: 2000, quantity: 5}").path("data").path("openSession");

        assertThat(session.path("status").asString()).isEqualTo("OPEN");
        assertThat(session.path("openingCash").asLong()).isEqualTo(10_000);
        assertThat(session.path("expectedCash").asLong()).isEqualTo(10_000);
        assertThat(vaultBalance()).isEqualTo(before - 10_000);
        assertThat(movements(session, "SESSION_OPENED")).containsExactly(-10_000L);
        assertThat(current("opener").path("sessionId")).isEqualTo(session.path("sessionId"));
    }

    @Test
    void rejectsASecondOpenSessionOfTheTeller() throws Exception {
        open("twice", "{valueCents: 100, quantity: 1}");
        long before = vaultBalance();

        assertThat(code(open("twice", "{valueCents: 100, quantity: 1}"))).isEqualTo("SESSION_ALREADY_OPEN");
        assertThat(vaultBalance()).isEqualTo(before);
    }

    @Test
    void opensOnlyOneSessionWhenTheTellerAsksTwiceAtOnce() throws Exception {
        try (var pool = Executors.newFixedThreadPool(4)) {
            var calls = java.util.Collections.nCopies(
                    4, (java.util.concurrent.Callable<JsonNode>) () -> open("racer", "{valueCents: 100, quantity: 1}"));
            long opened = 0;
            for (var answer : pool.invokeAll(calls)) {
                opened += answer.get().path("errors").isMissingNode() ? 1 : 0;
            }
            assertThat(opened).isEqualTo(1);
        }
    }

    @Test
    void rejectsAnOpeningThatTheVaultCannotCover() throws Exception {
        long before = vaultBalance();

        assertThat(code(open("greedy", "{valueCents: 10000, quantity: 1000}"))).isEqualTo("INSUFFICIENT_VAULT_FUNDS");
        assertThat(vaultBalance()).isEqualTo(before);
        assertThat(current("greedy").isNull()).isTrue();
    }

    @Test
    void closesWithoutDifferenceAndReturnsTheCashToTheVault() throws Exception {
        long before = vaultBalance();
        JsonNode session =
                open("exact", "{valueCents: 2000, quantity: 32}").path("data").path("openSession");

        JsonNode closed = close("exact", session, "{valueCents: 2000, quantity: 32}", null)
                .path("data")
                .path("closeSession");

        assertThat(closed.path("status").asString()).isEqualTo("RECONCILED");
        assertThat(closed.path("difference").asLong()).isZero();
        assertThat(vaultBalance()).isEqualTo(before);
        assertThat(movements(session, "SESSION_CLOSED")).containsExactly(64_000L);
    }

    @Test
    void recordsAShortageOnlyWithAJustification() throws Exception {
        JsonNode session =
                open("short", "{valueCents: 100, quantity: 10}").path("data").path("openSession");

        assertThat(code(close("short", session, "{valueCents: 100, quantity: 9}", null)))
                .isEqualTo("JUSTIFICATION_REQUIRED");
        JsonNode closed = close("short", session, "{valueCents: 100, quantity: 9}", "a coin fell")
                .path("data")
                .path("closeSession");

        assertThat(closed.path("status").asString()).isEqualTo("DIFFERENCE_PENDING_ACKNOWLEDGEMENT");
        assertThat(closed.path("difference").asLong()).isEqualTo(-100);
        assertThat(jdbc.sql("SELECT difference_type || ' ' || amount_cents FROM session_differences"
                                + " WHERE session_id = :id")
                        .param("id", id(session))
                        .query(String.class)
                        .single())
                .isEqualTo("SHORTAGE 100");
    }

    @Test
    void letsATellerCloseOnlyTheirOwnSession() throws Exception {
        JsonNode session =
                open("owner", "{valueCents: 100, quantity: 1}").path("data").path("openSession");

        assertThat(code(close("intruder", session, "{valueCents: 100, quantity: 1}", null)))
                .isEqualTo("NOT_FOUND");
    }

    @Test
    void keepsTheTillOperationsForTellers() throws Exception {
        JsonNode answer = graphql("member.BOARD", "{ currentSession { sessionId } }");

        assertThat(code(answer)).isEqualTo("FORBIDDEN");
    }

    @Test
    void publishesTheSessionEventsOfTheContract() throws Exception {
        JsonNode session =
                open("events", "{valueCents: 100, quantity: 3}").path("data").path("openSession");
        close("events", session, "{valueCents: 100, quantity: 3}", null);

        await().untilAsserted(() -> assertThat(
                        jdbc.sql("SELECT count(*) FROM outbox WHERE event_key = :id AND published_at IS NOT NULL")
                                .param("id", id(session).toString())
                                .query(Long.class)
                                .single())
                .isEqualTo(2));
        List<ConsumerRecord<String, String>> own = published(id(session).toString());
        assertThat(own)
                .hasSize(2)
                .allSatisfy(record -> assertThat(record.topic()).isEqualTo("vault-reconciliation.events"));
        assertThat(AsyncApiContract.validate("SessionOpened", own.get(0).value()))
                .isEmpty();
        assertThat(AsyncApiContract.validate("SessionClosed", own.get(1).value()))
                .isEmpty();
    }

    private List<ConsumerRecord<String, String>> published(String key) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID());
        List<ConsumerRecord<String, String>> found = new ArrayList<>();
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("vault-reconciliation.events"));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(200)).forEach(record -> {
                    if (key.equals(record.key())) {
                        found.add(record);
                    }
                });
                return found.size() >= 2;
            });
        }
        return found;
    }

    private List<Long> movements(JsonNode session, String reason) {
        return jdbc.sql("SELECT change_cents FROM vault_movements WHERE reference_id = :id AND reason = :reason")
                .param("id", id(session))
                .param("reason", reason)
                .query(Long.class)
                .list();
    }
}
