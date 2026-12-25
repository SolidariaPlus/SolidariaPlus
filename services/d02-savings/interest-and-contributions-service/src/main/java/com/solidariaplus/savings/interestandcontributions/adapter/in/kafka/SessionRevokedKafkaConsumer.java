package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RevokeSessionUseCase;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Every pod has its own group, so each one learns every revocation (ADR-083). */
@Component
@InboundAdapter
public class SessionRevokedKafkaConsumer {

    static final String SESSION_REVOKED = "ec.solidariaplus.identity.SessionRevoked.v1";

    private final RevokeSessionUseCase revoke;
    private final JsonMapper mapper;

    public SessionRevokedKafkaConsumer(RevokeSessionUseCase revoke, JsonMapper mapper) {
        this.revoke = revoke;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.contributions.kafka.topics.identity-events:identity-access.events}",
            groupId = "interest-and-contributions-session-revoked-${HOSTNAME:${random.uuid}}",
            properties = "auto.offset.reset=latest")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!SESSION_REVOKED.equals(event.type())) {
            return;
        }
        boolean allSessions = "ALL_SESSIONS".equals(event.requiredText("scope"));
        revoke.revoke(new RevokeSessionUseCase.Command(
                allSessions ? null : event.requiredText("sessionId", "sessionRef"),
                allSessions ? event.requiredText("subject") : null,
                event.requiredInstant("revokedAt")));
    }
}
