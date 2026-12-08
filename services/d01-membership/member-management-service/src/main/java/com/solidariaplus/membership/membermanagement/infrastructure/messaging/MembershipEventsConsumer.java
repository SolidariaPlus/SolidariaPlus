package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.application.service.MembershipSignalService;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Events of MS-02, MS-04 and MS-07 consumed by MS-01 (KAN-15 D-01 section 1.2). */
@Component
public class MembershipEventsConsumer {
    private static final String BOND = "ec.solidariaplus.membership.";
    private static final String DEPOSITS = "ec.solidariaplus.deposits.";
    private static final String LOANS = "ec.solidariaplus.loans.";

    private final JsonMapper mapper;
    private final MembershipSignalService signals;
    private final MemberManagementMetrics metrics;

    public MembershipEventsConsumer(
            JsonMapper mapper, MembershipSignalService signals, MemberManagementMetrics metrics) {
        this.mapper = mapper;
        this.signals = signals;
        this.metrics = metrics;
    }

    @KafkaListener(
            topics = {"smart-kyc-onboarding.events", "interest-and-contributions.events", "portfolio-recovery.events"})
    public void consume(ConsumerRecord<String, String> record) {
        boolean handled = false;
        try {
            IncomingCloudEvent event = mapper.readValue(record.value(), IncomingCloudEvent.class);
            // Other event types of these topics are not for MS-01.
            if (InboundEventContract.validate(event) == null) {
                handled = true;
                return;
            }
            // The events written while handling this one keep its correlation and cite it as their cause.
            CorrelationContext.set(event.correlationid() != null ? event.correlationid() : Uuids.v7(), event.id());
            dispatch(event);
            handled = true;
        } finally {
            CorrelationContext.clear();
            metrics.recordConsumerResult(record.topic(), handled ? "success" : "failure");
        }
    }

    private void dispatch(IncomingCloudEvent event) {
        switch (event.type()) {
            case BOND + "BondCertified.v1" -> signals.bondCertified(event.id(), memberId(event));
            case BOND + "BondRejected.v1" ->
                signals.bondRejected(
                        event.id(),
                        memberId(event),
                        event.data().path("reasonCode").asString("OTHER"));
            case DEPOSITS + "MemberInArrears.v1" ->
                signals.restrictionReported(event.id(), memberId(event), Restriction.CONTRIBUTION_ARREARS);
            case DEPOSITS + "ArrearsCleared.v1" ->
                signals.restrictionCleared(event.id(), memberId(event), Restriction.CONTRIBUTION_ARREARS);
            case LOANS + "MemberDelinquent.v1" ->
                signals.restrictionReported(event.id(), memberId(event), Restriction.CREDIT_DELINQUENCY);
            case LOANS + "DelinquencyCleared.v1" ->
                signals.restrictionCleared(event.id(), memberId(event), Restriction.CREDIT_DELINQUENCY);
            default -> {}
        }
    }

    private static UUID memberId(IncomingCloudEvent event) {
        return UUID.fromString(event.data().path("memberId").asString());
    }
}
