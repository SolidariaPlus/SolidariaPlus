package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.infrastructure.cache.ValkeyRevokedSessions;
import java.time.Instant;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** SessionRevoked of MS-17: revoked tokens are rejected until they expire (ADR-083). */
@Component
public class SessionRevokedConsumer {
    private final JsonMapper mapper;
    private final ValkeyRevokedSessions revokedSessions;

    public SessionRevokedConsumer(JsonMapper mapper, ValkeyRevokedSessions revokedSessions) {
        this.mapper = mapper;
        this.revokedSessions = revokedSessions;
    }

    @KafkaListener(topics = "identity-access.events")
    public void consume(String payload) {
        IncomingCloudEvent event = mapper.readValue(payload, IncomingCloudEvent.class);
        if (!"ec.solidariaplus.identity.SessionRevoked.v1".equals(event.type())) {
            return;
        }
        JsonNode data = event.data();
        Instant revokedAt = Instant.parse(data.path("revokedAt").asString());
        Instant expireBy = Instant.parse(data.path("tokensExpireBy").asString());
        if ("SESSION".equals(data.path("scope").asString())) {
            revokedSessions.revokeSession(data.path("sessionId").asString(), revokedAt, expireBy);
        } else {
            revokedSessions.revokeSubject(data.path("subject").asString(), revokedAt, expireBy);
        }
    }
}
