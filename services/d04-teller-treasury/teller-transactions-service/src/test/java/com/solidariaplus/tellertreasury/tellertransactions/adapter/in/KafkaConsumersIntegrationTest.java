package com.solidariaplus.tellertreasury.tellertransactions.adapter.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

@Tag("integration")
@SpringBootTest(
        properties = {
            InboundAdapterTest.INBOUND,
            "solidaria.teller.kafka.retry-intervals-ms=100,100",
            "spring.kafka.consumer.auto-offset-reset=earliest"
        })
class KafkaConsumersIntegrationTest extends InboundAdapterTest {

    private static final String VAULT = "vault-reconciliation.events";
    private static final String DEPOSITS = "interest-and-contributions.events";
    private static final String PORTFOLIO = "portfolio-recovery.events";
    private static final String IDENTITY = "identity-access.events";
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static {
        KAFKA.start();
    }

    @DynamicPropertySource
    static void kafka(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<Object, Object> template;

    private static String event(UUID id, String type, String data) {
        return """
                {"specversion":"1.0","id":"%s","source":"test","type":"%s","data":%s}
                """.formatted(id, type, data);
    }

    @Test
    void replicatesSessionsKeepingTheTrace() {
        UUID session = UUID.randomUUID();
        UUID opened = UUID.randomUUID();
        UUID closed = UUID.randomUUID();
        AtomicReference<String> trace = new AtomicReference<>();
        doAnswer(invocation -> {
                    trace.set(currentTraceId());
                    return null;
                })
                .when(replicate)
                .opened(eq(opened), any());
        ProducerRecord<Object, Object> record = new ProducerRecord<>(
                VAULT, "k", event(opened, "ec.solidariaplus.cash.SessionOpened.v1", """
                        {"sessionId":"%s","tellerSub":"teller-1","stationId":"ST-01","openingCashCents":0,
                        "businessDate":"2026-10-01","openedAt":"2026-10-01T13:00:00Z"}""".formatted(session)));
        record.headers().add("traceparent", TRACEPARENT.getBytes(StandardCharsets.UTF_8));

        template.send(record);
        template.send(VAULT, "k", event(closed, "ec.solidariaplus.cash.SessionClosed.v1", """
                {"sessionId":"%s","closedAt":"2026-10-01T21:00:00Z"}""".formatted(session)));

        verify(replicate, timeout(30_000))
                .closed(closed, new SessionId(session), Instant.parse("2026-10-01T21:00:00Z"));
        verify(replicate)
                .opened(
                        opened,
                        TillSession.open(
                                new SessionId(session),
                                new Subject("teller-1"),
                                "ST-01",
                                MoneyCents.ZERO,
                                LocalDate.of(2026, 10, 1),
                                Instant.parse("2026-10-01T13:00:00Z")));
        assertThat(trace.get()).isEqualTo(TRACE_ID);
    }

    @Test
    void advancesTheSagaWithTheRepliesOfBothLedgers() {
        String data = """
                {"reversalId":"%s","transactionId":"%s","paymentId":"%s","outcome":"%s","errorCode":"BLOCKED",
                "completedAt":"2026-10-01T14:00:00Z"}""";
        UUID id = UUID.randomUUID();

        template.send(
                DEPOSITS, "k", event(UUID.randomUUID(), "ec.solidariaplus.deposits.DailyAccrualSummary.v1", "{}"));
        template.send(
                DEPOSITS,
                "k",
                event(
                        UUID.randomUUID(),
                        "ec.solidariaplus.deposits.PaymentReversalCompleted.v1",
                        data.formatted(id, id, id, "COMPLETED")));
        template.send(
                PORTFOLIO,
                "k",
                event(
                        UUID.randomUUID(),
                        "ec.solidariaplus.loans.PaymentReversalCompleted.v1",
                        data.formatted(id, id, id, "FAILED")));

        verify(replies, timeout(30_000))
                .apply(argThat((ApplyReversalReplyUseCase.Reply reply) ->
                        reply != null && reply.step() == CompensationStep.CONTRIBUTION_PAYMENT && reply.completed()));
        verify(replies, timeout(30_000))
                .apply(argThat((ApplyReversalReplyUseCase.Reply reply) ->
                        reply != null && reply.step() == CompensationStep.LOAN_PAYMENT && !reply.completed()));
    }

    @Test
    void revokesOneSessionOrAllOfThem() {
        String data = """
                {"sessionId":"sid-9","subject":"user-9","scope":"%s","reason":"LOGOUT",
                "revokedAt":"2026-10-01T14:00:00Z","tokensExpireBy":"2026-10-01T14:10:00Z"}""";
        String type = "ec.solidariaplus.identity.SessionRevoked.v1";
        Instant at = Instant.parse("2026-10-01T14:00:00Z");

        template.send(IDENTITY, "k", event(UUID.randomUUID(), type, data.formatted("SESSION")));
        template.send(IDENTITY, "k", event(UUID.randomUUID(), type, data.formatted("ALL_SESSIONS")));

        verify(revoke, timeout(30_000))
                .revoke(new RevokeSessionUseCase.Command("sid-9", "user-9", at, at.plusSeconds(600)));
        verify(revoke, timeout(30_000))
                .revoke(new RevokeSessionUseCase.Command(null, "user-9", at, at.plusSeconds(600)));
    }

    @Test
    void deadLettersInvalidEventsAtOnceAndUnknownSessionsAfterTheirRetries() {
        UUID session = UUID.randomUUID();
        doThrow(new DomainException(DomainException.Code.NOT_FOUND, "unknown"))
                .when(replicate)
                .closed(any(), eq(new SessionId(session)), any());
        String unknown = event(UUID.randomUUID(), "ec.solidariaplus.cash.SessionClosed.v1", """
                {"sessionId":"%s","closedAt":"2026-10-01T21:00:00Z"}""".formatted(session));

        template.send(VAULT, "d", "not json");
        template.send(VAULT, "d", unknown);

        assertThat(deadLetters(VAULT, 2)).containsExactly("not json", unknown);
        verify(replicate, timeout(30_000).times(3)).closed(any(), eq(new SessionId(session)), any());
    }

    private static List<String> deadLetters(String topic, int expected) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dead-letter-check",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<String> values = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic + ".teller-transactions.dlt"));
            long deadline = System.currentTimeMillis() + 30_000;
            while (values.size() < expected && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> values.add(record.value()));
            }
        }
        return values;
    }
}
