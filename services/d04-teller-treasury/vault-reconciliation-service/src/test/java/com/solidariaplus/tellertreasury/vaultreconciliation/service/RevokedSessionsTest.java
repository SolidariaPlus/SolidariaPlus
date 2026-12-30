package com.solidariaplus.tellertreasury.vaultreconciliation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class RevokedSessionsTest {

    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final Instant EXPIRES = NOW.plusSeconds(900);

    private final StringRedisTemplate valkey = mock(StringRedisTemplate.class);

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);

    private final RevokedSessions revoked = new RevokedSessions(valkey, "vr:", Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void stubValues() {
        when(valkey.opsForValue()).thenReturn(values);
    }

    @Test
    void revokesOneSessionUntilItsTokensExpire() {
        revoked.revoke("sid-1", "sub-1", NOW, EXPIRES);

        verify(values).set("vr:revoked:sid-1", "1");
        verify(valkey).expireAt("vr:revoked:sid-1", EXPIRES);
        when(valkey.hasKey("vr:revoked:sid-1")).thenReturn(true);
        assertThat(revoked.isRevoked("sid-1", "sub-1", NOW)).isTrue();
    }

    @Test
    void revokesEveryTokenIssuedBeforeTheRevocation() {
        revoked.revoke(null, "sub-1", NOW, EXPIRES);

        verify(values).set("vr:revoked-subject:sub-1", NOW.toString());
        when(values.get("vr:revoked-subject:sub-1")).thenReturn(NOW.toString());
        assertThat(revoked.isRevoked("sid-2", "sub-1", NOW.minusSeconds(1))).isTrue();
        assertThat(revoked.isRevoked("sid-2", "sub-1", null)).isTrue();
        assertThat(revoked.isRevoked("sid-2", "sub-1", NOW.plusSeconds(1))).isFalse();
    }

    @Test
    void ignoresARevocationAlreadyExpired() {
        revoked.revoke("sid-1", "sub-1", NOW.minusSeconds(900), NOW);

        verify(values, never()).set(any(), any());
    }
}
