package com.solidariaplus.membership.membermanagement.infrastructure.simulation;

import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stands for MS-02 smart-kyc-onboarding-service while it is not implemented: certifies the common bond
 * of every pending candidate by publishing BondCertified on the topic of MS-02, so the event follows the
 * real consumer path. Only for localhost and QA; it never exists in production. Remove it, together with
 * infra/messaging/kafka/acls.nonprod.conf, when MS-02 publishes the decision.
 */
@Component
@Profile("(local | qa) & !prod")
@ConditionalOnProperty(name = BondCertificationSimulator.ENABLED, havingValue = "true")
public class BondCertificationSimulator {
    static final String ENABLED = "app.simulation.bond-certification.enabled";

    private static final Logger LOG = LoggerFactory.getLogger(BondCertificationSimulator.class);
    private static final String TOPIC = "smart-kyc-onboarding.events";
    /** A decision that was not applied after this time is published again. */
    private static final Duration REPUBLISH_AFTER = Duration.ofMinutes(1);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper mapper;
    private final Clock clock;
    private final Map<UUID, Instant> published = new ConcurrentHashMap<>();

    public BondCertificationSimulator(
            JdbcClient jdbc, KafkaTemplate<String, String> kafka, JsonMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.simulation.bond-certification.poll-interval:5s}")
    public void certifyPendingCandidates() {
        Instant now = clock.instant();
        published.values().removeIf(sentAt -> sentAt.plus(REPUBLISH_AFTER).isBefore(now));
        List<Candidate> candidates = jdbc.sql("SELECT member_id, bond_type FROM members"
                        + " WHERE status = 'PENDING' AND bond_certified_at IS NULL"
                        + " ORDER BY registered_at DESC LIMIT 100")
                .query((row, index) ->
                        new Candidate(row.getObject("member_id", UUID.class), row.getString("bond_type")))
                .list();
        for (Candidate candidate : candidates) {
            if (!published.containsKey(candidate.memberId())) {
                publish(candidate, now);
                published.put(candidate.memberId(), now);
            }
        }
    }

    private void publish(Candidate candidate, Instant now) {
        String memberId = candidate.memberId().toString();
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("specversion", "1.0");
        event.put("id", Uuids.v7().toString());
        event.put("source", "/services/smart-kyc-onboarding-service");
        event.put("type", "ec.solidariaplus.membership.BondCertified.v1");
        event.put("subject", memberId);
        event.put("time", now.toString());
        event.put("datacontenttype", "application/json");
        event.put("dataschema", "urn:solidariaplus:schema:membership:BondCertified:v1");
        event.put(
                "data",
                Map.of(
                        "memberId", memberId,
                        "kycFileId", Uuids.v7().toString(),
                        "bondType", candidate.bondType(),
                        "decidedAt", now.toString()));
        kafka.send(TOPIC, memberId, mapper.writeValueAsString(event)).join();
        LOG.info("Simulated bond certification published (member_id={})", memberId);
    }

    private record Candidate(UUID memberId, String bondType) {}
}
