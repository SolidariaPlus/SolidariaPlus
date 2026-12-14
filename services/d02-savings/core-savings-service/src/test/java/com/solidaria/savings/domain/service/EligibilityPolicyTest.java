package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class EligibilityPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private final EligibilityPolicy policy = new EligibilityPolicy();

    @Test
    void canDebitReturnsTrueWhenEligibleAndHeartbeatFresh() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);

        assertThat(policy.canDebit(snapshot, NOW.minusSeconds(120), NOW)).isTrue();
    }

    @Test
    void canDebitReturnsFalseWhenNotEligible() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", false, 1);

        assertThat(policy.canDebit(snapshot, NOW.minusSeconds(60), NOW)).isFalse();
    }

    @Test
    void canDebitReturnsFalseWhenHeartbeatStale() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);

        assertThat(policy.canDebit(snapshot, NOW.minusSeconds(400), NOW)).isFalse();
    }

    @Test
    void canDebitReturnsTrueAtExactWindow() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);

        assertThat(policy.canDebit(snapshot, NOW.minusSeconds(300), NOW)).isTrue();
    }

    @Test
    void canDebitReturnsFalseWhenSnapshotIsNull() {
        assertThat(policy.canDebit(null, NOW.minusSeconds(60), NOW)).isFalse();
    }

    @Test
    void canDebitReturnsFalseWhenHeartbeatIsNull() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);

        assertThat(policy.canDebit(snapshot, null, NOW)).isFalse();
    }

    @Test
    void canDebitReturnsFalseWhenHeartbeatIsInTheFuture() {
        MemberEligibilitySnapshot snapshot = new MemberEligibilitySnapshot("member-1", true, 1);

        assertThat(policy.canDebit(snapshot, NOW.plusSeconds(10), NOW)).isFalse();
    }
}
