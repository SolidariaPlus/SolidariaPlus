package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Revocations of MS-17, kept until the last token they reject expires (ADR-083). Naturally idempotent. */
@Service
public class RevokedSessions {

    private final StringRedisTemplate valkey;
    private final String prefix;
    private final Clock clock;

    public RevokedSessions(
            StringRedisTemplate valkey, @Value("${solidaria.vault.cache.key-prefix}") String prefix, Clock clock) {
        this.valkey = valkey;
        this.prefix = prefix;
        this.clock = clock;
    }

    /** A null session revokes every token of the subject issued until {@code revokedAt}. */
    public void revoke(String sessionId, String subject, Instant revokedAt, Instant expiresAt) {
        if (!expiresAt.isAfter(clock.instant())) {
            return;
        }
        if (sessionId != null) {
            store(sessionKey(sessionId), "1", expiresAt);
        } else {
            store(subjectKey(subject), revokedAt.toString(), expiresAt);
        }
    }

    public boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
        if (sessionId != null && Boolean.TRUE.equals(valkey.hasKey(sessionKey(sessionId)))) {
            return true;
        }
        String revokedAt = valkey.opsForValue().get(subjectKey(subject));
        return revokedAt != null && (issuedAt == null || !issuedAt.isAfter(Instant.parse(revokedAt)));
    }

    private String sessionKey(String sessionId) {
        return prefix + "revoked:" + sessionId;
    }

    private String subjectKey(String subject) {
        return prefix + "revoked-subject:" + subject;
    }

    private void store(String key, String value, Instant expiresAt) {
        valkey.opsForValue().set(key, value);
        valkey.expireAt(key, expiresAt);
    }
}
