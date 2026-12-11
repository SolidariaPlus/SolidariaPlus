package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class EligibilityPolicyTest {

    private final EligibilityPolicy policy = new EligibilityPolicy();

    private RegulatoryParameterSet defaultParams() {
        return new RegulatoryParameterSet("v1", com.solidaria.savings.domain.MoneyCents.of(1000000));
    }

    @Test
    void canDebitReturnsTrueWhenEligibleAndHeartbeatFresh() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(120); // 2 minutes ago

        assertThat(policy.canDebit(snapshot, heartbeat, now, defaultParams())).isTrue();
    }

    @Test
    void canDebitReturnsFalseWhenNotEligible() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", false, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(60);

        assertThat(policy.canDebit(snapshot, heartbeat, now, defaultParams())).isFalse();
    }

    @Test
    void canDebitReturnsFalseWhenHeartbeatStale() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(400); // 6 minutes 40 seconds > 5 min window

        assertThat(policy.canDebit(snapshot, heartbeat, now, defaultParams())).isFalse();
    }

    @Test
    void canDebitReturnsTrueAtExactWindow() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(300); // exactly 5 minutes

        assertThat(policy.canDebit(snapshot, heartbeat, now, defaultParams())).isTrue();
    }

    @Test
    void canDebitReturnsFalseWhenSnapshotIsNull() {
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(60);

        assertThat(policy.canDebit(null, heartbeat, now, defaultParams())).isFalse();
    }

    @Test
    void canDebitReturnsFalseWhenHeartbeatIsNull() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");

        assertThat(policy.canDebit(snapshot, null, now, defaultParams())).isFalse();
    }

    @Test
    void canDepositAlwaysReturnsTrue() {
        assertThat(policy.canDeposit()).isTrue();
    }

    @Test
    void canDebitUsesCustomFreshnessWindow() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                com.solidaria.savings.domain.MoneyCents.of(1000000),
                new java.math.BigDecimal("5"),
                com.solidaria.savings.domain.MoneyCents.of(0),
                com.solidaria.savings.domain.MoneyCents.of(0),
                120,
                Duration.ofMinutes(1) // 1 minute window
                );
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(90); // 1.5 minutes > 1 minute window

        assertThat(policy.canDebit(snapshot, heartbeat, now, params)).isFalse();
    }
}
