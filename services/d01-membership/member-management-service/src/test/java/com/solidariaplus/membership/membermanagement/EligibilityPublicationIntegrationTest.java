package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.application.event.EligibilityHeartbeatPublisher;
import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.application.service.MemberLifecycleService;
import com.solidariaplus.membership.membermanagement.application.service.MembershipSignalService;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** EligibilityChanged, EligibilityHeartbeat and the cache (KAN-66, ADR-001, ADR-002). */
class EligibilityPublicationIntegrationTest extends IntegrationTestBase {

    @Autowired
    private RegisterCandidateService registration;

    @Autowired
    private MemberLifecycleService lifecycle;

    @Autowired
    private MembershipSignalService signals;

    @Autowired
    private MemberQueryService queries;

    @Autowired
    private EligibilityCachePort cache;

    @Autowired
    private EligibilityHeartbeatPublisher heartbeat;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JsonMapper mapper;

    @Test
    void publishesOneVersionPerChangeAndNothingForRepeatedFacts() {
        UUID memberId = activeMember();
        UUID notice = Uuids.v7();

        signals.restrictionReported(notice, memberId, Restriction.CONTRIBUTION_ARREARS);
        signals.restrictionReported(notice, memberId, Restriction.CONTRIBUTION_ARREARS);
        // The same fact in a new event changes nothing either.
        signals.restrictionReported(Uuids.v7(), memberId, Restriction.CONTRIBUTION_ARREARS);
        signals.restrictionCleared(Uuids.v7(), memberId, Restriction.CREDIT_DELINQUENCY);
        signals.restrictionCleared(Uuids.v7(), memberId, Restriction.CONTRIBUTION_ARREARS);
        lifecycle.suspend(memberId);

        List<JsonNode> changes = eligibilityChanges(memberId);
        assertThat(changes)
                .extracting(change -> change.path("data").path("version").asInt())
                .containsExactly(2, 3, 4, 5);
        assertThat(changes.get(1).path("data").path("restrictions").toString()).isEqualTo("[\"CONTRIBUTION_ARREARS\"]");
        assertThat(changes.get(1).path("data").path("canVote").asBoolean()).isFalse();
        assertThat(changes.get(1).path("data").path("canTransact").asBoolean()).isTrue();
        assertThat(changes.get(2).path("data").path("canVote").asBoolean()).isTrue();
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(unpublished(memberId)).isZero());
    }

    @Test
    void keepsTheCacheAtTheNewestVersion() {
        UUID memberId = activeMember();
        Eligibility beforeChange = queries.eligibility(memberId);

        lifecycle.suspend(memberId);
        // A slow reader that loaded the row before the commit writes its value late.
        cache.put(memberId, beforeChange);

        assertThat(cache.get(memberId)).hasValueSatisfying(eligibility -> {
            assertThat(eligibility.version()).isEqualTo(beforeChange.version() + 1);
            assertThat(eligibility.canTransact()).isFalse();
        });
    }

    @Test
    void sendsAHeartbeatWithTheWatermarkOfTheLastPublishedEvent() {
        UUID memberId = activeMember();
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(unpublished(memberId)).isZero());
        UUID lastEventId = jdbc.sql("""
                        SELECT event_id FROM outbox
                        WHERE published_at IS NOT NULL AND topic = 'member-management.events'
                        AND event_type <> 'EligibilityHeartbeat' ORDER BY created_at DESC, event_id DESC LIMIT 1
                        """).query(UUID.class).single();

        heartbeat.publishHeartbeat();

        JsonNode event = mapper.readTree(jdbc.sql("""
                        SELECT payload FROM outbox WHERE event_type = 'EligibilityHeartbeat'
                        ORDER BY created_at DESC LIMIT 1
                        """).query(String.class).single());
        assertThat(event.path("type").asString()).isEqualTo("ec.solidariaplus.membership.EligibilityHeartbeat.v1");
        assertThat(event.path("subject").asString()).isEqualTo("heartbeat");
        assertThat(event.path("data").propertyNames())
                .containsExactlyInAnyOrder("watermark", "lastEventId", "emittedAt");
        assertThat(event.path("data").path("lastEventId").asString()).isEqualTo(lastEventId.toString());
        assertThat(Instant.parse(event.path("data").path("watermark").asString()))
                .isBeforeOrEqualTo(
                        Instant.parse(event.path("data").path("emittedAt").asString()));
    }

    @Test
    void emitsTheHeartbeatEveryMinute() throws NoSuchMethodException {
        Scheduled schedule = EligibilityHeartbeatPublisher.class
                .getMethod("publishHeartbeat")
                .getAnnotation(Scheduled.class);

        assertThat(schedule.fixedRate()).isEqualTo(60_000);
    }

    @Test
    void letsOnlyOneReplicaSendSoThatVersionsStayInOrder() throws SQLException {
        try (Connection otherReplica = dataSource.getConnection();
                Statement statement = otherReplica.createStatement()) {
            statement.execute("SELECT pg_advisory_lock(hashtext('member-management.outbox'))");
            UUID memberId = activeMember();

            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(() -> unpublished(memberId) > 0);

            statement.execute("SELECT pg_advisory_unlock(hashtext('member-management.outbox'))");
            await().atMost(Duration.ofSeconds(30))
                    .untilAsserted(() -> assertThat(unpublished(memberId)).isZero());
        }
    }

    private UUID activeMember() {
        long number = ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L);
        UUID memberId = registration
                .register(new RegisterCandidateService.Command(
                        "Synthetic Person",
                        String.valueOf(number),
                        "0990000000",
                        "synthetic@example.ec",
                        "Street 1",
                        BondType.FAMILY_GROUP))
                .memberId();
        signals.bondCertified(Uuids.v7(), memberId);
        lifecycle.admit(memberId, ThreadLocalRandom.current().nextInt(100_000, 900_000), LocalDate.of(2026, 1, 2));
        return memberId;
    }

    private List<JsonNode> eligibilityChanges(UUID memberId) {
        return jdbc.sql("""
                        SELECT payload FROM outbox WHERE event_type = 'EligibilityChanged' AND event_key = :key
                        ORDER BY created_at, event_id
                        """).param("key", memberId.toString()).query(String.class).list().stream()
                .map(mapper::readTree)
                .toList();
    }

    private long unpublished(UUID memberId) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE event_key = :key AND published_at IS NULL")
                .param("key", memberId.toString())
                .query(Long.class)
                .single();
    }
}
