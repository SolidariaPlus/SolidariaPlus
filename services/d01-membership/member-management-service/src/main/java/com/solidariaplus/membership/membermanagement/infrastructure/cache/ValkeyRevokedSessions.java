package com.solidariaplus.membership.membermanagement.infrastructure.cache;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Revocations reported by MS-17, kept until the last affected access token expires. */
@Component
public class ValkeyRevokedSessions {
    private final StringRedisTemplate valkey;
    private final Clock clock;
    private final String prefix;

    public ValkeyRevokedSessions(
            StringRedisTemplate valkey, Clock clock, @Value("${app.cache.key-prefix}") String prefix) {
        this.valkey = valkey;
        this.clock = clock;
        this.prefix = prefix + "revoked:";
    }

    public void revokeSession(String sessionId, Instant revokedAt, Instant tokensExpireBy) {
        store("sid:" + sessionId, revokedAt, tokensExpireBy);
    }

    public void revokeSubject(String subject, Instant revokedAt, Instant tokensExpireBy) {
        store("sub:" + subject, revokedAt, tokensExpireBy);
    }

    private void store(String key, Instant revokedAt, Instant tokensExpireBy) {
        Duration remaining = Duration.between(clock.instant(), tokensExpireBy);
        if (remaining.isPositive()) {
            valkey.opsForValue().set(prefix + key, revokedAt.toString(), remaining);
        }
    }

    /** True for a revoked session, or a token of the subject issued before all sessions were revoked. */
    public boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
        if (sessionId != null && Boolean.TRUE.equals(valkey.hasKey(prefix + "sid:" + sessionId))) {
            return true;
        }
        String revokedAt = valkey.opsForValue().get(prefix + "sub:" + subject);
        return revokedAt != null && issuedAt != null && !issuedAt.isAfter(Instant.parse(revokedAt));
    }
}
