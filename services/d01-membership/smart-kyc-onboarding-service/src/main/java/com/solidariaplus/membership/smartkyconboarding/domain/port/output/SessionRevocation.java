package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.UuidV7;
import java.time.Instant;
import java.util.UUID;

public record SessionRevocation(
        UUID eventId,
        String subject,
        UUID sessionId,
        Scope scope,
        Reason reason,
        Instant revokedAt,
        Instant tokensExpireBy) {

    public SessionRevocation {
        UuidV7.require(eventId, "eventId");
        if (sessionId != null) {
            UuidV7.require(sessionId, "sessionId");
        }
        if (subject == null
                || subject.isBlank()
                || scope == null
                || reason == null
                || revokedAt == null
                || tokensExpireBy == null
                || tokensExpireBy.isBefore(revokedAt)
                || (scope == Scope.SESSION && sessionId == null)) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "Session revocation fields are invalid");
        }
    }

    public enum Scope {
        SESSION,
        ALL_SESSIONS
    }

    public enum Reason {
        SIGN_OUT,
        REFRESH_TOKEN_REUSE,
        MEMBERSHIP_ENDED,
        DIRECTORY_ACCOUNT_DISABLED,
        ADMINISTRATIVE
    }
}
