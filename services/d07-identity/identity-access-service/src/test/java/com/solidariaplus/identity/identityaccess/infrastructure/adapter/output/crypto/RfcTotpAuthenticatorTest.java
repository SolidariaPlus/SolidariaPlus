package com.solidariaplus.identity.identityaccess.infrastructure.adapter.output.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class RfcTotpAuthenticatorTest {
    private final RfcTotpAuthenticator totp = new RfcTotpAuthenticator();

    @Test
    void verifiesTheRfc6238Sha1TestVector() {
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

        assertThat(totp.verify(secret, "287082", Instant.ofEpochSecond(59))).isTrue();
        assertThat(totp.verify(secret, "000000", Instant.ofEpochSecond(59))).isFalse();
    }
}
