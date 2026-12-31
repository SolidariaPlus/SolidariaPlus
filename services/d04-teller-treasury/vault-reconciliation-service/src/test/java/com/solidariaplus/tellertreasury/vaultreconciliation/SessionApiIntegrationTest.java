package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
class SessionApiIntegrationTest extends IntegrationTest {

    private static final String FIELDS =
            "sessionId status openingCash expectedCash countedCash difference stationId tellerSub";

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        KAFKA.start();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper mapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private RevokedSessions revokedSessions;

    /** A token is "subject.ROLE". */
    @BeforeEach
    void stubs() {
        when(jwtDecoder.decode(any())).thenAnswer(call -> {
            String[] parts = call.<String>getArgument(0).split("[.]");
            return Jwt.withTokenValue(call.getArgument(0))
                    .header("alg", "none")
                    .subject(parts[0])
                    .claim("roles", List.of(parts[1]))
                    .claim("sid", "session-" + parts[0])
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(600))
                    .build();
        });
    }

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

    private JsonNode open(String teller, String count) throws Exception {
        return graphql(
                teller + ".TELLER",
                "mutation { openSession(stationId: \"ST-01\", count: [" + count + "]) { " + FIELDS + " } }");
    }

    private JsonNode close(String teller, JsonNode session, String count, String justification) throws Exception {
        String reason = justification == null ? "" : ", justification: \"" + justification + "\"";
        return graphql(
                teller + ".TELLER",
                "mutation { closeSession(sessionId: \"" + id(session) + "\", count: [" + count + "]" + reason + ") { "
                        + FIELDS + " } }");
    }

    private JsonNode current(String teller) throws Exception {
        return graphql(teller + ".TELLER", "{ currentSession { " + FIELDS + " } }")
                .path("data")
                .path("currentSession");
    }

    private JsonNode graphql(String token, String query) throws Exception {
        var started = mockMvc.perform(post("/graphql")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("query", query))))
                .andReturn();
        var finished = started.getRequest().isAsyncStarted()
                ? mockMvc.perform(asyncDispatch(started)).andReturn()
                : started;
        return mapper.readTree(finished.getResponse().getContentAsString());
    }

    private static String code(JsonNode answer) {
        return answer.path("errors").path(0).path("extensions").path("code").asString();
    }

    private static UUID id(JsonNode session) {
        return UUID.fromString(session.path("sessionId").asString());
    }

    private long vaultBalance() {
        return jdbc.sql("SELECT balance_cents FROM vaults").query(Long.class).single();
    }

    private List<Long> movements(JsonNode session, String reason) {
        return jdbc.sql("SELECT change_cents FROM vault_movements WHERE reference_id = :id AND reason = :reason")
                .param("id", id(session))
                .param("reason", reason)
                .query(Long.class)
                .list();
    }
}
