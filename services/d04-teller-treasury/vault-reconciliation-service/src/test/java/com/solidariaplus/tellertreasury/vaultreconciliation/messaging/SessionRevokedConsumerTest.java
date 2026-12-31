package com.solidariaplus.tellertreasury.vaultreconciliation.messaging;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SessionRevokedConsumerTest {

    private final RevokedSessions revoked = mock(RevokedSessions.class);
    private final SessionRevokedConsumer consumer = new SessionRevokedConsumer(revoked, new JsonMapper());

    @Test
    void revokesTheSessionOfTheEvent() {
        consumer.consume(event("ec.solidariaplus.identity.SessionRevoked.v1", "SESSION"));

        verify(revoked)
                .revoke("sid-1", "sub-1", Instant.parse("2026-12-30T12:00:00Z"), Instant.parse("2026-12-30T12:15:00Z"));
    }

    @Test
    void revokesTheSubjectWhenEverySessionIsRevoked() {
        consumer.consume(event("ec.solidariaplus.identity.SessionRevoked.v1", "ALL_SESSIONS"));

        verify(revoked)
                .revoke(null, "sub-1", Instant.parse("2026-12-30T12:00:00Z"), Instant.parse("2026-12-30T12:15:00Z"));
    }

    @Test
    void ignoresOtherIdentityEvents() {
        consumer.consume(event("ec.solidariaplus.identity.UserCreated.v1", "SESSION"));

        verifyNoInteractions(revoked);
    }

    @Test
    void rejectsAMalformedEvent() {
        assertThatThrownBy(() -> consumer.consume("{")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume("{\"specversion\":\"1.0\"}"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static String event(String type, String scope) {
        return """
                {"specversion":"1.0","id":"019393ba-3b66-779f-8df6-e7c180d4edc0",
                 "source":"/services/identity-access-service","type":"%s",
                 "data":{"scope":"%s","sessionId":"sid-1","subject":"sub-1",
                         "revokedAt":"2026-12-30T12:00:00Z","tokensExpireBy":"2026-12-30T12:15:00Z"}}
                """.formatted(type, scope);
    }
}
