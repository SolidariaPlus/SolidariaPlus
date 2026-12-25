package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReplicateMemberUseCase;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Keeps the replica of the members of MS-01. */
@Component
@InboundAdapter
public class MemberEventsKafkaConsumer {

    static final String ADMITTED = "ec.solidariaplus.membership.MemberAdmitted.v1";
    static final String SUSPENDED = "ec.solidariaplus.membership.MemberSuspended.v1";
    static final String ENDED = "ec.solidariaplus.membership.MembershipEnded.v1";

    private final ReplicateMemberUseCase replicate;
    private final JsonMapper mapper;

    public MemberEventsKafkaConsumer(ReplicateMemberUseCase replicate, JsonMapper mapper) {
        this.replicate = replicate;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.contributions.kafka.topics.member-events:member-management.events}",
            groupId = "interest-and-contributions-member-events")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        boolean active;
        switch (event.type()) {
            case ADMITTED -> active = true;
            case SUSPENDED, ENDED -> active = false;
            default -> {
                return;
            }
        }
        replicate.replicate(event.id(), event.requiredUuid("memberId", "memberRef"), active, event.requiredTime());
    }
}
