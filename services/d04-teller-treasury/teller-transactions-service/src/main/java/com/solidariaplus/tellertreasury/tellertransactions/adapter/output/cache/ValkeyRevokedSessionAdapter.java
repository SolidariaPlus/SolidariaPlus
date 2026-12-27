package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.cache;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Revocations of MS-17, kept until the last token they reject expires (ADR-083). */
@Component
@OutboundAdapter
public class ValkeyRevokedSessionAdapter implements RevokedSessionPort {

    private static final String SESSION = "revoked";
    private static final String SUBJECT = "revoked-subject";

    private final StringRedisTemplate valkey;
    private final ValkeyKeys keys;

    public ValkeyRevokedSessionAdapter(StringRedisTemplate valkey, ValkeyKeys keys) {
        this.valkey = valkey;
        this.keys = keys;
    }

    @Override
    public void revokeSession(String sessionId, Instant expiresAt) {
        store(keys.of(SESSION, sessionId), "1", expiresAt);
    }

    @Override
    public void revokeSubject(String subject, Instant revokedAt, Instant expiresAt) {
        store(keys.of(SUBJECT, subject), revokedAt.toString(), expiresAt);
    }

    @Override
    public boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
        if (sessionId != null && Boolean.TRUE.equals(valkey.hasKey(keys.of(SESSION, sessionId)))) {
            return true;
        }
        String revokedAt = valkey.opsForValue().get(keys.of(SUBJECT, subject));
        return revokedAt != null && (issuedAt == null || !issuedAt.isAfter(Instant.parse(revokedAt)));
    }

    private void store(String key, String value, Instant expiresAt) {
        valkey.opsForValue().set(key, value);
        valkey.expireAt(key, expiresAt);
    }
}
