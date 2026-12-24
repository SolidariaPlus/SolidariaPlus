package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.OpenSavingsAccountUseCase;
import com.solidaria.savings.application.command.SyncEligibilityReplicaUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumes {@code member-management.events}: admission opens the account and makes the member eligible, an
 * eligibility change updates the replica, a heartbeat keeps it fresh. Ordering by version watermark is enforced by the
 * replica, so redeliveries and out-of-order events are harmless (ADR-093). Failures are retried and then dead-lettered
 * by the error handler of {@link KafkaConsumerConfig}.
 */
@Component
public class MemberEventsKafkaConsumer {

    /** Types as MS-01 publishes them; {@link CloudEventEnvelope#name()} also accepts the kebab-case spelling. */
    static final String MEMBER_ADMITTED = "ec.solidariaplus.membership.MemberAdmitted.v1";

    static final String ELIGIBILITY_CHANGED = "ec.solidariaplus.membership.EligibilityChanged.v1";
    static final String ELIGIBILITY_HEARTBEAT = "ec.solidariaplus.membership.EligibilityHeartbeat.v1";
    static final String CURRENCY = "USD";

    private static final Logger LOG = LoggerFactory.getLogger(MemberEventsKafkaConsumer.class);

    private final OpenSavingsAccountUseCase openAccount;
    private final SyncEligibilityReplicaUseCase eligibility;
    private final JsonMapper mapper;

    public MemberEventsKafkaConsumer(
            OpenSavingsAccountUseCase openAccount, SyncEligibilityReplicaUseCase eligibility, JsonMapper mapper) {
        this.openAccount = openAccount;
        this.eligibility = eligibility;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${savings.kafka.topics.member-events:member-management.events}",
            groupId = "${savings.kafka.groups.member-events:core-savings-member-events}")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        switch (event.name()) {
            case "memberadmitted" -> {
                String memberId = event.requiredTextAny("memberId", "memberRef");
                var admittedAt = event.requiredInstant("admittedAt");
                openAccount.execute(
                        new OpenSavingsAccountUseCase.OpenAccountCommand(event.id(), memberId, CURRENCY, admittedAt));
                eligibility.memberAdmitted(memberId, admittedAt);
            }
            // MS-01 states what the member may do; only canTransact matters to the savings ledger
            case "eligibilitychanged" ->
                eligibility.eligibilityChanged(
                        event.requiredTextAny("memberId", "memberRef"),
                        event.requiredInt("version"),
                        event.requiredBoolean("canTransact"),
                        event.requiredInstantAny("effectiveAt", "changedAt"));
            case "eligibilityheartbeat" -> {
                var emittedAt = event.requiredInstant("emittedAt");
                var watermark = event.optionalInstant("watermark");
                eligibility.heartbeat(watermark == null ? emittedAt : watermark, emittedAt);
            }
            default -> LOG.debug("Ignoring event of type {}", event.type());
        }
    }
}
