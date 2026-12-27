package com.solidariaplus.tellertreasury.tellertransactions.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyCentsTest {

    @Test
    void addsAndSubtractsInIntegerCents() {
        assertThat(new MoneyCents(10662).plus(new MoneyCents(2000))).isEqualTo(new MoneyCents(12662));
        assertThat(new MoneyCents(100).minus(new MoneyCents(100))).isEqualTo(MoneyCents.ZERO);
    }

    @Test
    void rejectsNegativeAmounts() {
        assertThatThrownBy(() -> new MoneyCents(-1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> MoneyCents.ZERO.minus(new MoneyCents(1))).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsBlankSubjects() {
        assertThatThrownBy(() -> new Subject(" ")).isInstanceOf(DomainException.class);
    }
}
