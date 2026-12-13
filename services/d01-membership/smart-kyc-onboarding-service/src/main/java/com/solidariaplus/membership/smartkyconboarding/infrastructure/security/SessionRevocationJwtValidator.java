package com.solidariaplus.membership.smartkyconboarding.infrastructure.security;

import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/** Checks both session- and subject-wide revocations; store failures reject the token. */
public final class SessionRevocationJwtValidator implements OAuth2TokenValidator<Jwt> {
    private static final OAuth2Error INVALID_TOKEN = new OAuth2Error("invalid_token", "Token is not authorized.", null);
    private final SessionRevocationPort revocations;

    public SessionRevocationJwtValidator(SessionRevocationPort revocations) {
        this.revocations = revocations;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null
                || subject.isBlank()
                || !isStringList(jwt.getClaim("roles"))
                || !isStringList(jwt.getClaim("fn"))
                || !isOptionalText(jwt.getClaim("mid"))
                || !isUuidV7(jwt.getClaim("sid"))) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
        try {
            return revocations.isRevoked(subject, jwt.getClaimAsString("sid"), Instant.now())
                    ? OAuth2TokenValidatorResult.failure(INVALID_TOKEN)
                    : OAuth2TokenValidatorResult.success();
        } catch (RuntimeException unavailable) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
    }

    private static boolean isStringList(Object claim) {
        return claim == null
                || claim instanceof Collection<?> values
                        && values.stream().allMatch(value -> value instanceof String && !((String) value).isBlank());
    }

    private static boolean isOptionalText(Object claim) {
        return claim == null || claim instanceof String value && !value.isBlank();
    }

    private static boolean isUuidV7(Object claim) {
        if (!(claim instanceof String value)) {
            return false;
        }
        try {
            UUID sessionId = UUID.fromString(value);
            return sessionId.version() == 7 && sessionId.toString().equals(value);
        } catch (IllegalArgumentException invalidUuid) {
            return false;
        }
    }
}
