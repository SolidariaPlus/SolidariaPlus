package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.infrastructure.messaging.OutboxRetention;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;

/** Concurrency, cache consistency, audit records, retention and invalid inbound records. */
class PersistenceAndMessagingIntegrationTest extends AcceptanceTestBase {

    @Autowired
    private MemberQueryService queries;

    @Autowired
    private OutboxRetention retention;

    @Autowired
    private StringRedisTemplate valkey;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Test
    void serializesConcurrentChangesOfOneMemberWithoutLosingAny() throws Exception {
        UUID memberId = activeMember();
        int before = queries.eligibility(memberId).version();

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<?>> changes = List.of(
                    pool.submit(
                            () -> signals.restrictionReported(Uuids.v7(), memberId, Restriction.CONTRIBUTION_ARREARS)),
                    pool.submit(
                            () -> signals.restrictionReported(Uuids.v7(), memberId, Restriction.CREDIT_DELINQUENCY)));
            for (Future<?> change : changes) {
                change.get();
            }
        }

        assertThat(queries.member(memberId).eligibility().version()).isEqualTo(before + 2);
        // The cached copy is the newest one, whatever order the two commits finished in.
        assertThat(queries.eligibility(memberId))
                .usingRecursiveComparison()
                .ignoringFields("effectiveAt")
                .isEqualTo(queries.member(memberId).eligibility());
    }

    @Test
    void cachesEligibilityWithATtlAndWithoutPersonalData() {
        UUID memberId = activeMember();
        String key = "mm:elig:" + memberId;

        assertThat(valkey.getExpire(key)).isBetween(1L, 60L);
        assertThat(valkey.opsForValue().get(key)).doesNotContain("Synthetic", "synthetic@example.ec", "0990000000");

        lifecycle.suspend(memberId);

        assertThat(queries.eligibility(memberId).canTransact()).isFalse();
    }

    @Test
    void recordsEveryActionInTheAuditTopicWithTheEventsOfItsTransaction() {
        UUID memberId = activeMember();
        lifecycle.suspend(memberId);

        List<JsonNode> events = eventsOf(memberId);
        assertThat(events.stream()
                        .filter(event -> event.path("data").has("action"))
                        .map(event -> event.path("data").path("action").asString()))
                .containsExactlyInAnyOrder("CANDIDATE_REGISTERED", "MEMBER_ADMITTED", "MEMBER_SUSPENDED");
        JsonNode suspended = events.stream()
                .filter(event -> event.path("type").asString().endsWith("MemberSuspended.v1"))
                .findFirst()
                .orElseThrow();
        // MemberSuspended, EligibilityChanged and the AuditRecord share the correlation id.
        assertThat(events.stream()
                        .filter(event -> event.path("correlationid")
                                .asString()
                                .equals(suspended.path("correlationid").asString())))
                .hasSize(3);
    }

    @Test
    void deletesOnlyOldDeliveredRows() {
        UUID memberId = candidate().memberId();
        UUID pending = Uuids.v7();
        UUID delivered = Uuids.v7();
        insertOutboxRow(pending, "now() - interval '30 days'", "NULL", "now()");
        insertOutboxRow(delivered, "now() - interval '30 days'", "now() - interval '30 days'", "NULL");
        candidate();

        retention.purge();

        assertThat(rows(pending)).isOne();
        assertThat(rows(delivered)).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM outbox WHERE event_key = ?")
                        .param(memberId.toString())
                        .query(Long.class)
                        .single())
                .isPositive();
        jdbc.sql("DELETE FROM outbox WHERE event_id = ?").param(pending).update();
    }

    @Test
    void parksARecordThatBreaksItsContractWithoutProcessingIt() {
        UUID eventId = Uuids.v7();

        kafka.send(
                        "portfolio-recovery.events",
                        "invalid",
                        "{\"specversion\":\"1.0\",\"id\":\"" + eventId + "\",\"source\":"
                                + "\"/services/portfolio-recovery-service\","
                                + "\"type\":\"ec.solidariaplus.loans.MemberDelinquent.v1\",\"data\":{}}")
                .join();

        consume(
                "portfolio-recovery.events.member-management.dlt",
                records -> records.stream().anyMatch(r -> r.value().contains(eventId.toString())));
        assertThat(jdbc.sql("SELECT count(*) FROM processed_events WHERE event_id = ?")
                        .param(eventId)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    private List<JsonNode> eventsOf(UUID memberId) {
        return jdbc
                .sql("SELECT payload FROM outbox WHERE event_key = ?")
                .param(memberId.toString())
                .query(String.class)
                .list()
                .stream()
                .map(mapper::readTree)
                .toList();
    }

    /** A row with failed_at set is never sent, so the relay leaves the pending one alone. */
    private void insertOutboxRow(UUID id, String createdAt, String publishedAt, String failedAt) {
        jdbc.sql("INSERT INTO outbox (event_id, topic, event_type, event_key, payload, created_at, published_at, "
                        + "failed_at) VALUES (?, 'member-management.events', 'EligibilityHeartbeat', 'heartbeat', "
                        + "'{}', " + createdAt + ", " + publishedAt + ", " + failedAt + ")")
                .param(id)
                .update();
    }

    private long rows(UUID eventId) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE event_id = ?")
                .param(eventId)
                .query(Long.class)
                .single();
    }
}
