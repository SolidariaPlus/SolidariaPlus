package com.solidariaplus.tellertreasury.vaultreconciliation.messaging;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** One group for all pods: they share the store of revocations (ADR-083). */
@Component
public class SessionRevokedConsumer {

    static final String REVOKED = "ec.solidariaplus.identity.SessionRevoked.v1";

    private final RevokedSessions revokedSessions;
    private final JsonMapper mapper;

    public SessionRevokedConsumer(RevokedSessions revokedSessions, JsonMapper mapper) {
        this.revokedSessions = revokedSessions;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.vault.kafka.topics.identity-events:identity-access.events}",
            groupId = "vault-reconciliation-session-revoked")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!REVOKED.equals(event.type())) {
            return;
        }
        boolean allSessions = "ALL_SESSIONS".equals(event.requiredText("scope"));
        revokedSessions.revoke(
                allSessions ? null : event.requiredText("sessionId"),
                event.requiredText("subject"),
                event.requiredInstant("revokedAt"),
                event.requiredInstant("tokensExpireBy"));
    }
}
