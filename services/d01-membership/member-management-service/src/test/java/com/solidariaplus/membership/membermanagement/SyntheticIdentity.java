package com.solidariaplus.membership.membermanagement;

import java.util.concurrent.ThreadLocalRandom;

/** Valid synthetic identity numbers, computed independently of the rule under test. */
final class SyntheticIdentity {
    private SyntheticIdentity() {}

    static String next() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String base = "17" + random.nextInt(6) + "%06d".formatted(random.nextInt(1_000_000));
        int sum = 0;
        for (int i = 0; i < base.length(); i++) {
            int product = (base.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1);
            sum += product / 10 + product % 10;
        }
        return base + (10 - sum % 10) % 10;
    }
}
