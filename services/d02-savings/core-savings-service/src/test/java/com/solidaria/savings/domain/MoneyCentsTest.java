package com.solidaria.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyCentsTest {

    @Test
    void ofCreatesPositiveAmount() {
        MoneyCents money = MoneyCents.of(1000);
        assertThat(money.cents()).isEqualTo(1000);
        assertThat(money.isNegative()).isFalse();
        assertThat(money.isZero()).isFalse();
    }

    @Test
    void ofCreatesZeroAmount() {
        MoneyCents money = MoneyCents.of(0);
        assertThat(money.isZero()).isTrue();
        assertThat(money.isNegative()).isFalse();
    }

    @Test
    void ofCreatesNegativeAmount() {
        MoneyCents money = MoneyCents.of(-500);
        assertThat(money.isNegative()).isTrue();
        assertThat(money.cents()).isEqualTo(-500);
    }

    @Test
    void addSumsTwoAmounts() {
        MoneyCents result = MoneyCents.of(1000).add(MoneyCents.of(500));
        assertThat(result.cents()).isEqualTo(1500);
    }

    @Test
    void addWithNegativeAmount() {
        MoneyCents result = MoneyCents.of(1000).add(MoneyCents.of(-300));
        assertThat(result.cents()).isEqualTo(700);
    }

    @Test
    void subtractReducesAmount() {
        MoneyCents result = MoneyCents.of(1000).subtract(MoneyCents.of(300));
        assertThat(result.cents()).isEqualTo(700);
    }

    @Test
    void negateFlipsSign() {
        MoneyCents result = MoneyCents.of(500).negate();
        assertThat(result.cents()).isEqualTo(-500);
    }

    @Test
    void multiplyScalesAmount() {
        MoneyCents result = MoneyCents.of(100).multiply(5);
        assertThat(result.cents()).isEqualTo(500);
    }

    @Test
    void compareToOrdersCorrectly() {
        assertThat(MoneyCents.of(100).compareTo(MoneyCents.of(200))).isNegative();
        assertThat(MoneyCents.of(200).compareTo(MoneyCents.of(100))).isPositive();
        assertThat(MoneyCents.of(100).compareTo(MoneyCents.of(100))).isZero();
    }

    @Test
    void ofMajorUnitsParsesDecimal() {
        MoneyCents money = MoneyCents.ofMajorUnits("10.50");
        assertThat(money.cents()).isEqualTo(1050);
    }

    @Test
    void ofMajorUnitsParsesWholeNumber() {
        MoneyCents money = MoneyCents.ofMajorUnits("10");
        assertThat(money.cents()).isEqualTo(1000);
    }

    @Test
    void ofMajorUnitsParsesNegativeDecimal() {
        MoneyCents money = MoneyCents.ofMajorUnits("-5.25");
        assertThat(money.cents()).isEqualTo(-525);
    }

    @Test
    void ofMajorUnitsRoundsHalfUp() {
        MoneyCents money = MoneyCents.ofMajorUnits("10.005");
        assertThat(money.cents()).isEqualTo(1001);
    }

    @Test
    void ofMajorUnitsThrowsOnBlank() {
        assertThatThrownBy(() -> MoneyCents.ofMajorUnits("")).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void toMajorUnitsStringFormatsCorrectly() {
        assertThat(MoneyCents.of(1050).toMajorUnitsString()).isEqualTo("10.50");
        assertThat(MoneyCents.of(-525).toMajorUnitsString()).isEqualTo("-5.25");
        assertThat(MoneyCents.of(1000).toMajorUnitsString()).isEqualTo("10.00");
    }

    @Test
    void addOverflowThrows() {
        MoneyCents max = MoneyCents.of(Long.MAX_VALUE);
        assertThatThrownBy(() -> max.add(MoneyCents.of(1))).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void subtractOverflowThrows() {
        MoneyCents min = MoneyCents.of(Long.MIN_VALUE);
        assertThatThrownBy(() -> min.subtract(MoneyCents.of(1))).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void multiplyOverflowThrows() {
        MoneyCents large = MoneyCents.of(Long.MAX_VALUE / 2);
        assertThatThrownBy(() -> large.multiply(3)).isInstanceOf(ArithmeticException.class);
    }
}
