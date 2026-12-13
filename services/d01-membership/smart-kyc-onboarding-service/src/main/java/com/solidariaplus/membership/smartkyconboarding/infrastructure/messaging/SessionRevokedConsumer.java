package com.solidariaplus.membership.smartkyconboarding.infrastructure.messaging;

import com.solidariaplus.membership.smartkyconboarding.application.command.RevokeSessionCommand;
import com.solidariaplus.membership.smartkyconboarding.application.port.input.RevokeSessionUseCase;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Validates and applies SessionRevoked CloudEvents; the port implementation makes replay idempotent. */
@Component
@ConditionalOnProperty(name = "app.messaging.kafka-enabled", havingValue = "true")
public final class SessionRevokedConsumer {
    private static final String EVENT_TYPE = "ec.solidariaplus.identity.SessionRevoked.v1";
    private static final String DATA_SCHEMA = "urn:solidariaplus:schema:identity:SessionRevoked:v1";
    private final JsonMapper mapper;
    private final RevokeSessionUseCase revokeSession;

    public SessionRevokedConsumer(JsonMapper mapper, RevokeSessionUseCase revokeSession) {
        this.mapper = mapper;
        this.revokeSession = revokeSession;
    }

    @KafkaListener(topics = "identity-access.events", groupId = "smart-kyc-onboarding-service")
    public void consume(String payload) {
        revokeSession.revoke(parse(payload));
    }

    RevokeSessionCommand parse(String payload) {
        try {
            JsonNode event = mapper.readTree(payload);
            if (!"1.0".equals(text(event, "specversion"))
                    || !EVENT_TYPE.equals(text(event, "type"))
                    || !DATA_SCHEMA.equals(text(event, "dataschema"))
                    || !"/services/identity-access-service".equals(text(event, "source"))
                    || !"application/json".equals(text(event, "datacontenttype"))
                    || !validUuid(text(event, "correlationid"))
                    || !validInstant(text(event, "time"))) {
                throw new InvalidSessionRevocationEventException();
            }
            UUID eventId = uuid(text(event, "id"));
            JsonNode data = event.path("data");
            String subject = text(data, "subject");
            String scope = text(data, "scope");
            String reason = text(data, "reason");
            if (blank(subject) || !subject.equals(text(event, "subject"))) {
                throw new InvalidSessionRevocationEventException();
            }
            UUID sessionId = data.hasNonNull("sessionId") ? uuid(text(data, "sessionId")) : null;
            Instant revokedAt = Instant.parse(required(text(data, "revokedAt")));
            Instant tokensExpireBy = Instant.parse(required(text(data, "tokensExpireBy")));
            if (tokensExpireBy.isBefore(revokedAt)
                    || ("SESSION".equals(scope) && sessionId == null)
                    || (!"SESSION".equals(scope) && !"ALL_SESSIONS".equals(scope))) {
                throw new InvalidSessionRevocationEventException();
            }
            return new RevokeSessionCommand(eventId, subject, sessionId, scope, reason, revokedAt, tokensExpireBy);
        } catch (InvalidSessionRevocationEventException invalid) {
            throw invalid;
        } catch (RuntimeException invalid) {
            throw new InvalidSessionRevocationEventException();
        }
    }

    private static UUID uuid(String value) {
        UUID result = UUID.fromString(required(value));
        if (result.version() != 7) {
            throw new InvalidSessionRevocationEventException();
        }
        return result;
    }

    private static boolean validUuid(String value) {
        try {
            uuid(value);
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    private static String required(String value) {
        if (blank(value)) {
            throw new InvalidSessionRevocationEventException();
        }
        return value;
    }

    private static boolean validInstant(String value) {
        try {
            Instant.parse(required(value));
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    static final class InvalidSessionRevocationEventException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
