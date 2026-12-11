package com.solidariaplus.membership.smartkyconboarding.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class SessionRevocationJwtValidatorTest {
    private static final String VALID_SID = "0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90";

    @Test
    void revokedAndUnavailableStoresRejectTheToken() {
        SessionRevocationPort revocations = mock(SessionRevocationPort.class);
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "ES256")
                .subject("opaque-subject")
                .claim("sid", VALID_SID)
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
        SessionRevocationJwtValidator validator = new SessionRevocationJwtValidator(revocations);
        when(revocations.isRevoked(eq("opaque-subject"), eq(VALID_SID), any(Instant.class)))
                .thenReturn(true);

        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void malformedSubjectAndStoreFailuresFailClosed() {
        SessionRevocationPort revocations = mock(SessionRevocationPort.class);
        SessionRevocationJwtValidator validator = new SessionRevocationJwtValidator(revocations);
        Jwt noSubject = new Jwt(
                "token",
                Instant.parse("2026-11-25T15:00:00Z"),
                Instant.parse("2026-11-25T15:30:00Z"),
                Map.of("alg", "ES256"),
                Map.of("sid", VALID_SID));
        Jwt validSubject = Jwt.withTokenValue("token")
                .header("alg", "ES256")
                .subject("opaque-subject")
                .claim("sid", VALID_SID)
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
        when(revocations.isRevoked(eq("opaque-subject"), eq(VALID_SID), any(Instant.class)))
                .thenThrow(new IllegalStateException("store unavailable"));

        assertThat(validator.validate(noSubject).hasErrors()).isTrue();
        assertThat(validator.validate(validSubject).hasErrors()).isTrue();
    }

    @Test
    void missingMalformedAndNonV7SessionIdsAreRejectedBeforeLookup() {
        SessionRevocationPort revocations = mock(SessionRevocationPort.class);
        SessionRevocationJwtValidator validator = new SessionRevocationJwtValidator(revocations);
        Jwt missingSid = jwtWithoutSid();
        Jwt malformedSid = jwtWithSid("not-a-uuid");
        Jwt nonV7Sid = jwtWithSid("0192f3a0-7c41-4b2e-9a4d-3f5e8c1b2a90");

        assertThat(validator.validate(missingSid).hasErrors()).isTrue();
        assertThat(validator.validate(malformedSid).hasErrors()).isTrue();
        assertThat(validator.validate(nonV7Sid).hasErrors()).isTrue();
        verifyNoInteractions(revocations);
    }

    private static Jwt jwtWithoutSid() {
        return Jwt.withTokenValue("token")
                .header("alg", "ES256")
                .subject("opaque-subject")
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
    }

    private static Jwt jwtWithSid(String sid) {
        return Jwt.withTokenValue("token")
                .header("alg", "ES256")
                .subject("opaque-subject")
                .claim("sid", sid)
                .issuedAt(Instant.parse("2026-11-25T15:00:00Z"))
                .expiresAt(Instant.parse("2026-11-25T15:30:00Z"))
                .build();
    }
}
