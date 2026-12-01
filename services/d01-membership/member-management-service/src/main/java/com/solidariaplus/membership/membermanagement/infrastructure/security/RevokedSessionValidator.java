package com.solidariaplus.membership.membermanagement.infrastructure.security;

import com.solidariaplus.membership.membermanagement.infrastructure.cache.ValkeyRevokedSessions;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Added to the shared JWT decoder of libs/security. */
@Component
public class RevokedSessionValidator implements OAuth2TokenValidator<Jwt> {
    private static final OAuth2Error REVOKED = new OAuth2Error("invalid_token", "The session was revoked.", null);

    private final ValkeyRevokedSessions revokedSessions;

    public RevokedSessionValidator(ValkeyRevokedSessions revokedSessions) {
        this.revokedSessions = revokedSessions;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        return revokedSessions.isRevoked(token.getClaimAsString("sid"), token.getSubject(), token.getIssuedAt())
                ? OAuth2TokenValidatorResult.failure(REVOKED)
                : OAuth2TokenValidatorResult.success();
    }
}
