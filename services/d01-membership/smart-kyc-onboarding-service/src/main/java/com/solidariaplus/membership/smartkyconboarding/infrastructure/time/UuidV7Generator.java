package com.solidariaplus.membership.smartkyconboarding.infrastructure.time;

import com.solidariaplus.membership.smartkyconboarding.domain.port.output.IdGeneratorPort;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/** RFC 9562 UUIDv7: 48-bit Unix millisecond timestamp followed by random bits. */
public final class UuidV7Generator implements IdGeneratorPort {
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public UuidV7Generator() {
        this(Clock.systemUTC());
    }

    public UuidV7Generator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public UUID newUuidV7() {
        long millis = clock.millis();
        long high = (millis << 16) | 0x7000L | (random.nextLong() & 0x0FFFL);
        long low = (random.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(high, low);
    }
}
