package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.kafka;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** One group for all pods: they share the store of revocations (ADR-083). */
@Component
@InboundAdapter
public class SessionRevokedKafkaConsumer {

    static final String REVOKED = "ec.solidariaplus.identity.SessionRevoked.v1";

    private final RevokeSessionUseCase revoke;
    private final JsonMapper mapper;

    public SessionRevokedKafkaConsumer(RevokeSessionUseCase revoke, JsonMapper mapper) {
        this.revoke = revoke;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.teller.kafka.topics.identity-events:identity-access.events}",
            groupId = "teller-transactions-session-revoked")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!REVOKED.equals(event.type())) {
            return;
        }
        boolean allSessions = "ALL_SESSIONS".equals(event.requiredText("scope"));
        revoke.revoke(new RevokeSessionUseCase.Command(
                allSessions ? null : event.requiredText("sessionId"),
                event.requiredText("subject"),
                event.requiredInstant("revokedAt"),
                event.requiredInstant("tokensExpireBy")));
    }
}
