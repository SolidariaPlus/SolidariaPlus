package com.solidariaplus.membership.membermanagement.domain.model;

import java.security.SecureRandom;
import java.util.UUID;

/** UUIDv7 identifiers (KAN-15 section 3.2): millisecond timestamp followed by random bits. */
public final class Uuids {
    private static final SecureRandom RANDOM = new SecureRandom();

    private Uuids() {}

    public static UUID v7() {
        long mostSignificant = (System.currentTimeMillis() << 16) | 0x7000L | RANDOM.nextInt(0x1000);
        long leastSignificant = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(mostSignificant, leastSignificant);
    }
}
