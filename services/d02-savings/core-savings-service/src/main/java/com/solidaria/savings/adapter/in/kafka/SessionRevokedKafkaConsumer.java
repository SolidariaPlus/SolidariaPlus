package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.RevokeSessionUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumes {@code SessionRevoked} from {@code identity-access.events}. Every pod has a consumer group of its own, so
 * every pod receives every revocation and rejects the session within seconds (ADR-083). A pod that starts reads only
 * new events: older revocations expire after 10 minutes anyway.
 */
@Component
public class SessionRevokedKafkaConsumer {

    static final String SESSION_REVOKED = "ec.solidariaplus.identity.SessionRevoked.v1";

    private static final Logger LOG = LoggerFactory.getLogger(SessionRevokedKafkaConsumer.class);

    private final RevokeSessionUseCase revokeSession;
    private final JsonMapper mapper;

    public SessionRevokedKafkaConsumer(RevokeSessionUseCase revokeSession, JsonMapper mapper) {
        this.revokeSession = revokeSession;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${savings.kafka.topics.identity-events:identity-access.events}",
            groupId = "${savings.kafka.groups.session-revoked-prefix:core-savings-session-revoked}"
                    + "-${HOSTNAME:${random.uuid}}",
            properties = "auto.offset.reset=latest")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!"sessionrevoked".equals(event.name())) {
            LOG.debug("Ignoring event of type {}", event.type());
            return;
        }
        var revokedAt = event.requiredInstant("revokedAt");
        // ALL_SESSIONS revokes every token of the subject; any other scope names one session
        if ("ALL_SESSIONS".equals(event.optionalText("scope"))) {
            revokeSession.execute(
                    RevokeSessionUseCase.RevokeSessionCommand.allSessionsOf(event.requiredText("subject"), revokedAt));
            return;
        }
        revokeSession.execute(new RevokeSessionUseCase.RevokeSessionCommand(
                event.requiredTextAny("sessionId", "sessionRef"), revokedAt));
    }
}
