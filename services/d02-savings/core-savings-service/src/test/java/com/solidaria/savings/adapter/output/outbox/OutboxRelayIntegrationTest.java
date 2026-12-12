package com.solidaria.savings.adapter.output.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.application.AccountOpenedDto;
import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.LimitBreachPreventedDto;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.support.KafkaTestSupport;
import com.solidaria.savings.support.SavingsTestContext;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The outbox relay against real PostgreSQL and Kafka: envelope, topics, latency and no duplicates across pods. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OutboxRelayIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");

    @Configuration
    static class KafkaConfig {
        @Bean
        KafkaTemplate<String, String> kafkaTemplate() {
            return KafkaTestSupport.template();
        }
    }

    private SavingsTestContext ctx;
    private OutboxRelayScheduler relay;
    private OutboxPort outbox;

    @BeforeAll
    void start() {
        ctx = SavingsTestContext.start(
                Map.of("savings.outbox.relay.enabled", "true", "savings.outbox.relay.batch-size", "50"),
                KafkaConfig.class);
        relay = ctx.bean(OutboxRelayScheduler.class);
        outbox = ctx.bean(OutboxPort.class);
    }

    @AfterAll
    void stop() {
        ctx.close();
    }

    private void stage(OutboxEvent... events) {
        ctx.transaction().executeWithoutResult(status -> outbox.publish(List.of(events)));
    }

    /** Stages after publishing whatever other tests left pending, so a test can count exactly its own rows. */
    private void stageAlone(OutboxEvent... events) {
        drain(relay);
        stage(events);
    }

    private int drain(OutboxRelayScheduler scheduler) {
        int total = 0;
        int published;
        while ((published = scheduler.relayBatch()) > 0) {
            total += published;
        }
        return total;
    }

    private static List<ConsumerRecord<String, String>> recordsOfKey(String topic, String key) {
        return KafkaTestSupport.consume(
                        topic,
                        Duration.ofSeconds(20),
                        records -> records.stream().anyMatch(r -> key.equals(r.key())))
                .stream()
                .filter(r -> key.equals(r.key()))
                .toList();
    }

    @Test
    void publishesACloudEventsEnvelopeWithTheTraceparent() throws Exception {
        String account = UUID.randomUUID().toString();
        stageAlone(new AccountOpenedDto(account, "member-1", "USD", NOW));

        assertThat(drain(relay)).isEqualTo(1);

        ConsumerRecord<String, String> record =
                recordsOfKey("core-savings.events", account).getFirst();
        JsonNode event = JSON.readTree(record.value());
        assertThat(event.path("specversion").asString()).isEqualTo("1.0");
        assertThat(event.path("type").asString()).isEqualTo("com.solidaria.savings.account-opened.v1");
        assertThat(event.path("source").asString()).isEqualTo("/services/core-savings-service");
        assertThat(event.path("subject").asString()).isEqualTo(account);
        assertThat(event.path("time").asString()).isEqualTo("2026-12-01T15:00:00Z");
        assertThat(event.path("datacontenttype").asString()).isEqualTo("application/json");
        assertThat(UUID.fromString(event.path("id").asString())).isNotNull();
        assertThat(event.path("data").path("accountRef").asString()).isEqualTo(account);
        assertThat(event.path("data").path("memberRef").asString()).isEqualTo("member-1");
        assertThat(event.path("data").path("currencyCode").asString()).isEqualTo("USD");
        String traceparent = event.path("traceparent").asString();
        assertThat(traceparent).matches("00-[0-9a-f]{32}-[0-9a-f]{16}-0[01]");
        assertThat(new String(record.headers().lastHeader("traceparent").value(), StandardCharsets.UTF_8))
                .isEqualTo(traceparent);
    }

    @Test
    void routesEachEventTypeToItsTopicWithOnlyTheFieldsOfTheContract() throws Exception {
        String account = UUID.randomUUID().toString();
        stageAlone(
                new MovementRecordedDto(
                        "mv-1", account, "member-2", MoneyCents.of(12_345), "USD", "DEPOSIT", "k1", NOW),
                new LimitBreachPreventedDto(account, "member-2", "N-04", "RESU", NOW),
                new AuditRecordDto("member-2", "ACCOUNT_CREDITED", account, NOW, "corr-1"));

        assertThat(drain(relay)).isEqualTo(3);

        List<ConsumerRecord<String, String>> savings = KafkaTestSupport.consume(
                        "core-savings.events",
                        Duration.ofSeconds(20),
                        r -> r.stream().filter(x -> account.equals(x.key())).count() >= 2)
                .stream()
                .filter(r -> account.equals(r.key()))
                .toList();
        assertThat(savings).hasSize(2);
        JsonNode movement = savings.stream()
                .map(r -> JSON.readTree(r.value()))
                .filter(e -> e.path("type").asString().endsWith("movement-recorded.v1"))
                .findFirst()
                .orElseThrow();
        assertThat(movement.path("data").propertyNames())
                .containsExactlyInAnyOrder(
                        "movementRef", "accountRef", "amountMinorUnits", "currencyCode", "recordedAt");
        assertThat(movement.path("data").path("amountMinorUnits").asLong()).isEqualTo(12_345);
        JsonNode breach = savings.stream()
                .map(r -> JSON.readTree(r.value()))
                .filter(e -> e.path("type").asString().endsWith("limit-breach-prevented.v1"))
                .findFirst()
                .orElseThrow();
        assertThat(breach.path("data").propertyNames())
                .containsExactlyInAnyOrder("accountRef", "limitCode", "preventedAt");
        assertThat(breach.path("data").path("limitCode").asString()).isEqualTo("N-04");

        JsonNode audit =
                JSON.readTree(recordsOfKey("audit.records", account).getFirst().value());
        assertThat(audit.path("type").asString()).isEqualTo("com.solidaria.audit.record.v1");
        assertThat(audit.path("data").propertyNames())
                .containsExactlyInAnyOrder("actorRef", "actionCode", "entityRef", "occurredAt", "correlationId");
    }

    @Test
    void marksTheRowsPublishedAndNeverSendsThemAgain() {
        String account = UUID.randomUUID().toString();
        stageAlone(new AccountOpenedDto(account, "member-3", "USD", NOW));

        assertThat(drain(relay)).isEqualTo(1);

        JdbcClient jdbc = ctx.jdbc();
        assertThat(jdbc.sql("SELECT status FROM outbox_events WHERE event_key = :k")
                        .param("k", account)
                        .query(String.class)
                        .single())
                .isEqualTo("PUBLISHED");
        assertThat(jdbc.sql("SELECT published_at IS NOT NULL FROM outbox_events WHERE event_key = :k")
                        .param("k", account)
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(relay.relayBatch()).isZero();
    }

    @Test
    void anEventThatRollsBackIsNeverPublished() {
        String account = UUID.randomUUID().toString();

        try {
            ctx.transaction().executeWithoutResult(status -> {
                outbox.publish(new AccountOpenedDto(account, "member-4", "USD", NOW));
                throw new IllegalStateException("business failure");
            });
        } catch (IllegalStateException expected) {
            // the use case failed after staging the event
        }

        assertThat(ctx.jdbc()
                        .sql("SELECT COUNT(*) FROM outbox_events WHERE event_key = :k")
                        .param("k", account)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void twoPodsPublishEveryStagedEventExactlyOnce() throws Exception {
        String marker = "pods-" + UUID.randomUUID();
        List<OutboxEvent> staged = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            staged.add(new AuditRecordDto("actor", "ACTION", marker, NOW, "c-" + i));
        }
        ctx.transaction().executeWithoutResult(status -> outbox.publish(staged));
        OutboxRelayScheduler podA = relay;
        OutboxRelayScheduler podB = new OutboxRelayScheduler(
                ctx.jdbc(), KafkaTestSupport.template(), ctx.bean(PlatformTransactionManager.class), JSON, 25, 5_000);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> pods = List.of(() -> drain(podA), () -> drain(podB));
            int published = 0;
            for (Future<Integer> f : pool.invokeAll(pods)) {
                published += f.get();
            }
            assertThat(published).isEqualTo(300);
        } finally {
            pool.shutdownNow();
        }

        List<ConsumerRecord<String, String>> received = KafkaTestSupport.consume(
                        "audit.records",
                        Duration.ofSeconds(30),
                        r -> r.stream().filter(x -> marker.equals(x.key())).count() >= 300)
                .stream()
                .filter(r -> marker.equals(r.key()))
                .toList();
        List<String> ids = received.stream()
                .map(r -> JSON.readTree(r.value()).path("id").asString())
                .toList();
        assertThat(ids).hasSize(300);
        assertThat(new HashSet<>(ids)).hasSize(300);
        Set<String> stagedIds = new HashSet<>(ctx.jdbc()
                .sql("SELECT event_id::text FROM outbox_events WHERE event_key = :k")
                .param("k", marker)
                .query(String.class)
                .list());
        assertThat(new HashSet<>(ids)).isEqualTo(stagedIds);
    }

    @Test
    void publishesAStagedEventInLessThan500Ms() throws Exception {
        // warm up the producer (metadata, connection), then measure the 200 ms polling loop end to end
        String warmup = UUID.randomUUID().toString();
        stage(new AccountOpenedDto(warmup, "member-w", "USD", NOW));
        drain(relay);
        recordsOfKey("core-savings.events", warmup);

        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.initialize();
        try {
            scheduler.scheduleWithFixedDelay(relay::relayBatch, Duration.ofMillis(200));
            long worst = 0;
            List<Long> samples = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                String account = UUID.randomUUID().toString();
                AtomicBoolean seen = new AtomicBoolean();
                Thread consumer = new Thread(() ->
                        seen.set(!recordsOfKey("core-savings.events", account).isEmpty()));
                consumer.start();
                Thread.sleep(2_000); // the consumer is subscribed and positioned before the event exists
                stage(new AccountOpenedDto(account, "member-l", "USD", NOW));
                long staged = System.nanoTime();
                long deadline = staged + Duration.ofSeconds(5).toNanos();
                while (System.nanoTime() < deadline && !publishedInDb(account)) {
                    Thread.sleep(5);
                }
                long elapsedMs = Duration.ofNanos(System.nanoTime() - staged).toMillis();
                worst = Math.max(worst, elapsedMs);
                samples.add(elapsedMs);
                consumer.join();
                assertThat(seen).isTrue();
            }
            // The typical run must meet the 500 ms target; one slow sample (GC, a busy Docker host) must not hide a
            // regression, so it is only bounded loosely
            long median = samples.stream().sorted().skip(2).findFirst().orElseThrow();
            assertThat(median).as("median commit-to-publish time in ms").isLessThan(500);
            assertThat(worst).as("worst commit-to-publish time in ms").isLessThan(1_500);
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    void leavesTheRowsPendingWhenKafkaDoesNotConfirm() {
        String account = UUID.randomUUID().toString();
        stage(new AccountOpenedDto(account, "member-5", "USD", NOW));
        KafkaTemplate<String, String> unreachable = KafkaTestSupport.template(
                "localhost:1",
                Map.of("max.block.ms", 300, "delivery.timeout.ms", 600, "request.timeout.ms", 300, "linger.ms", 0));
        OutboxRelayScheduler broken = new OutboxRelayScheduler(
                ctx.jdbc(), unreachable, ctx.bean(PlatformTransactionManager.class), JSON, 50, 800);

        assertThat(broken.relayBatch()).isZero();

        assertThat(ctx.jdbc()
                        .sql("SELECT status FROM outbox_events WHERE event_key = :k")
                        .param("k", account)
                        .query(String.class)
                        .single())
                .isEqualTo("PENDING");
        assertThat(drain(relay)).isGreaterThanOrEqualTo(1);
        assertThat(publishedInDb(account)).isTrue();
    }

    private boolean publishedInDb(String key) {
        return ctx.jdbc()
                .sql("SELECT status = 'PUBLISHED' FROM outbox_events WHERE event_key = :k")
                .param("k", key)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }
}
