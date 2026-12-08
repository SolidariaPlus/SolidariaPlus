package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.application.service.CertificateDownloadService;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.containers.GenericContainer;

/** Transaction and outbox failures, retries, and outages of the broker and of other dependencies. */
class ResilienceIntegrationTest extends AcceptanceTestBase {

    @Autowired
    private MemberQueryService queries;

    @Autowired
    private CertificateDownloadService certificates;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Test
    void changesNothingWhenTheEventCannotBeRecorded() {
        UUID memberId = activeMember();
        long candidates = count("members");

        withBrokenOutbox(() -> {
            assertThatThrownBy(() -> candidate()).isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> lifecycle.suspend(memberId)).isInstanceOf(DataAccessException.class);
        });

        assertThat(count("members")).isEqualTo(candidates);
        assertThat(status(memberId)).isEqualTo("ACTIVE");
    }

    @Test
    void issuesNoLinkWhenTheAccessCannotBeRecorded() {
        UUID memberId = activeMember();
        awaitCertificate(memberId);

        withBrokenOutbox(() -> assertThatThrownBy(() ->
                        certificates.download(memberId, new Actor(Uuids.v7().toString(), "TELLER")))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.ACCESS_RECORD_FAILED)));
    }

    @Test
    void keepsEventsInTheOutboxWhileTheBrokerIsDownAndDeliversThemAfterwards() {
        pause(KAFKA);
        UUID memberId;
        try {
            memberId = candidate().memberId();
            UUID pendingMember = memberId;
            await().during(Duration.ofSeconds(3))
                    .atMost(Duration.ofSeconds(10))
                    // MemberRegistered and the AuditRecord of the registration.
                    .until(() -> unpublished(pendingMember) == 2);
        } finally {
            unpause(KAFKA);
        }
        await().atMost(PATIENCE).until(() -> unpublished(memberId) == 0);
    }

    @Test
    void answersEligibilityFromTheDatabaseWhileTheCacheIsDown() {
        UUID memberId = activeMember();
        pause(VALKEY);
        try {
            lifecycle.suspend(memberId);

            assertThat(queries.eligibility(memberId).canTransact()).isFalse();
        } finally {
            unpause(VALKEY);
        }
    }

    @Test
    void keepsPublishingWhileObjectStorageIsDownAndGeneratesTheCertificateAfterwards() {
        pause(OBJECT_STORE);
        UUID memberId;
        try {
            memberId = activeMember();
            UUID admitted = memberId;
            // A hanging upload must not hold back the events of the member.
            await().atMost(Duration.ofSeconds(8)).until(() -> unpublished(admitted) == 0);
            assertThat(certificatesOf(admitted)).isZero();
        } finally {
            unpause(OBJECT_STORE);
        }
        awaitCertificate(memberId);
    }

    @Test
    void retriesAndThenParksARecordThatKeepsFailing() {
        UUID eventId = Uuids.v7();
        UUID unknownMember = Uuids.v7();
        Map<String, Object> data = Map.of(
                "memberId",
                unknownMember,
                "kycFileId",
                Uuids.v7(),
                "bondType",
                "FAMILY_GROUP",
                "decidedAt",
                "2026-01-02T00:00:00Z");
        String event = mapper.writeValueAsString(Map.of(
                "specversion", "1.0",
                "id", eventId,
                "source", "/services/smart-kyc-onboarding-service",
                "type", "ec.solidariaplus.membership.BondCertified.v1",
                "data", data));

        kafka.send("smart-kyc-onboarding.events", unknownMember.toString(), event)
                .join();

        consume(
                "smart-kyc-onboarding.events.member-management.dlt",
                records -> records.stream().anyMatch(r -> r.value().contains(eventId.toString())));
        // Every attempt rolled back, so a corrected replay would still be applied.
        assertThat(jdbc.sql("SELECT count(*) FROM processed_events WHERE event_id = ?")
                        .param(eventId)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    private void withBrokenOutbox(Runnable action) {
        String name = "reject_outbox_" + ThreadLocalRandom.current().nextInt(1_000_000);
        jdbc.sql("CREATE FUNCTION " + name + "() RETURNS trigger LANGUAGE plpgsql AS "
                        + "$$ BEGIN RAISE EXCEPTION 'outbox unavailable'; END $$")
                .update();
        jdbc.sql("CREATE TRIGGER " + name + " BEFORE INSERT ON outbox FOR EACH ROW EXECUTE FUNCTION " + name + "()")
                .update();
        try {
            action.run();
        } finally {
            jdbc.sql("DROP TRIGGER " + name + " ON outbox").update();
            jdbc.sql("DROP FUNCTION " + name + "()").update();
        }
    }

    private static void pause(GenericContainer<?> container) {
        container
                .getDockerClient()
                .pauseContainerCmd(container.getContainerId())
                .exec();
    }

    private static void unpause(GenericContainer<?> container) {
        container
                .getDockerClient()
                .unpauseContainerCmd(container.getContainerId())
                .exec();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private long certificatesOf(UUID memberId) {
        return jdbc.sql("SELECT count(*) FROM contribution_certificates WHERE member_id = ?")
                .param(memberId)
                .query(Long.class)
                .single();
    }

    private void awaitCertificate(UUID memberId) {
        await().atMost(PATIENCE).until(() -> certificatesOf(memberId) == 1);
    }
}
