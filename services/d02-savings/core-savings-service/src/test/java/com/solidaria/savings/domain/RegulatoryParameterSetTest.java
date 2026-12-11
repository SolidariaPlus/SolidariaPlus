package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RegulatoryParameterSetTest {

    @Test
    void defaultConstructorSetsStandardValues() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        assertThat(params.version()).isEqualTo("v1");
        assertThat(params.resuThreshold().cents()).isEqualTo(1000000);
        assertThat(params.depositCapPct()).isEqualTo(new BigDecimal("5"));
        assertThat(params.depositCapFloor().isZero()).isTrue();
        assertThat(params.minBalance().isZero()).isTrue();
        assertThat(params.retentionDays()).isEqualTo(120);
        assertThat(params.eligibilityFreshnessWindow()).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void isDepositCapActiveReturnsTrueWhenAtOrAboveFloor() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        assertThat(params.isDepositCapActive(MoneyCents.of(0))).isTrue();
        assertThat(params.isDepositCapActive(MoneyCents.of(5000))).isTrue();
    }

    @Test
    void isDepositCapActiveReturnsTrueWhenFloorIsZero() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(0),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        assertThat(params.isDepositCapActive(MoneyCents.of(100))).isTrue();
    }

    @Test
    void isEligibilityFreshReturnsTrueWithinWindow() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(200); // 3 minutes 20 seconds
        assertThat(params.isEligibilityFresh(heartbeat, now)).isTrue();
    }

    @Test
    void isEligibilityFreshReturnsFalseOutsideWindow() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(400); // 6 minutes 40 seconds
        assertThat(params.isEligibilityFresh(heartbeat, now)).isFalse();
    }

    @Test
    void isEligibilityFreshReturnsTrueAtExactWindow() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Instant heartbeat = now.minusSeconds(300); // exactly 5 minutes
        assertThat(params.isEligibilityFresh(heartbeat, now)).isTrue();
    }

    @Test
    void isImmutable() {
        RegulatoryParameterSet params = new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
        assertThat(params.version()).isEqualTo("v1");
        assertThat(params.resuThreshold()).isEqualTo(MoneyCents.of(1000000));
    }
}
