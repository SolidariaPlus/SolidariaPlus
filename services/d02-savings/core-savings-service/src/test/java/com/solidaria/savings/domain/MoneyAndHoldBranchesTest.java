package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MoneyAndHoldBranchesTest {

    @Test
    void majorUnitsAreParsedWithSignsAndShortOrMissingDecimals() {
        assertThat(MoneyCents.ofMajorUnits("12").cents()).isEqualTo(1_200);
        assertThat(MoneyCents.ofMajorUnits("12.").cents()).isEqualTo(1_200);
        assertThat(MoneyCents.ofMajorUnits("12.5").cents()).isEqualTo(1_250);
        assertThat(MoneyCents.ofMajorUnits(".75").cents()).isEqualTo(75);
        assertThat(MoneyCents.ofMajorUnits("-3.20").cents()).isEqualTo(-320);
        assertThat(MoneyCents.ofMajorUnits("+3.20").cents()).isEqualTo(320);
        assertThat(MoneyCents.ofMajorUnits(" 1.00 ").cents()).isEqualTo(100);
    }

    @Test
    void thirdDecimalRoundsHalfUpAndCanCarryIntoTheMajorPart() {
        assertThat(MoneyCents.ofMajorUnits("1.004").cents()).isEqualTo(100);
        assertThat(MoneyCents.ofMajorUnits("1.005").cents()).isEqualTo(101);
        assertThat(MoneyCents.ofMajorUnits("1.995").cents()).isEqualTo(200);
    }

    @Test
    void blankAmountsAreRejected() {
        assertThatThrownBy(() -> MoneyCents.ofMajorUnits(null)).isInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> MoneyCents.ofMajorUnits("  ")).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void arithmeticAndPredicatesWork() {
        MoneyCents ten = MoneyCents.of(10);
        assertThat(ten.add(MoneyCents.of(5)).cents()).isEqualTo(15);
        assertThat(ten.subtract(MoneyCents.of(15)).isNegative()).isTrue();
        assertThat(ten.negate().cents()).isEqualTo(-10);
        assertThat(ten.multiply(3).cents()).isEqualTo(30);
        assertThat(MoneyCents.of(0).isZero()).isTrue();
        assertThat(ten.isZero()).isFalse();
        assertThat(ten.compareTo(MoneyCents.of(11))).isNegative();
        assertThat(MoneyCents.of(-1_234).toMajorUnitsString()).isEqualTo("-12.34");
        assertThatThrownBy(() -> MoneyCents.of(Long.MAX_VALUE).add(ten)).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void aHoldIsActiveUntilItExpiresOrIsReleased() {
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        Hold hold = new Hold("h", "a", HoldType.COLLATERAL, MoneyCents.of(100), now.plusSeconds(60));

        assertThat(hold.isActive(now)).isTrue();
        assertThat(hold.isActive(now.plusSeconds(61))).isFalse();
        assertThat(hold.markAsReleased().isActive(now)).isFalse();
        assertThat(hold.markAsReleased().released()).isTrue();
        assertThat(hold.released()).isFalse();
    }
}
