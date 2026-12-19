package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator.Evaluation;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator.Limit;
import org.junit.jupiter.api.Test;

class PrudentialLimitEvaluatorTest {

    // RESU 10,000.00; cap 5 % from 100,000.00 of deposits
    private static final RegulatoryParameterSet PARAMS = new RegulatoryParameterSet(1, 1_000_000, 5, 10_000_000, 0);

    private final PrudentialLimitEvaluator evaluator = new PrudentialLimitEvaluator();

    @Test
    void allowsACreditUnderBothLimits() {
        Evaluation result = evaluator.evaluateCredit(100_000, 50_000, 100_000_000, PARAMS);

        assertThat(result.breach()).isEmpty();
        assertThat(result.belowDepositCapFloor()).isFalse();
    }

    @Test
    void rejectsABalanceAboveTheResuThreshold() {
        Evaluation result = evaluator.evaluateCredit(900_000, 100_001, 100_000_000, PARAMS);

        assertThat(result.breach()).hasValueSatisfying(b -> {
            assertThat(b.limit()).isEqualTo(Limit.RESU_THRESHOLD);
            assertThat(b.attemptedBalanceCents()).isEqualTo(1_000_001);
            assertThat(b.limitCents()).isEqualTo(1_000_000);
        });
    }

    @Test
    void allowsABalanceExactlyAtTheResuThreshold() {
        assertThat(evaluator
                        .evaluateCredit(900_000, 100_000, 1_000_000_000, PARAMS)
                        .breach())
                .isEmpty();
    }

    @Test
    void rejectsABalanceAboveFivePercentOfTheDeposits() {
        // deposits after the credit: 200,000.00 -> cap 10,000.00 would equal the RESU, so use 150,000.00 (cap 7,500.00)
        Evaluation result = evaluator.evaluateCredit(700_000, 100_000, 15_000_000 - 100_000, PARAMS);

        assertThat(result.breach()).hasValueSatisfying(b -> {
            assertThat(b.limit()).isEqualTo(Limit.DEPOSIT_CAP);
            assertThat(b.attemptedBalanceCents()).isEqualTo(800_000);
            assertThat(b.limitCents()).isEqualTo(750_000);
        });
    }

    @Test
    void doesNotEnforceTheCapBelowTheFloorAndWarns() {
        Evaluation result = evaluator.evaluateCredit(0, 500_000, 1_000_000, PARAMS);

        assertThat(result.breach()).isEmpty();
        assertThat(result.belowDepositCapFloor()).isTrue();
    }

    @Test
    void failsInsteadOfOverflowing() {
        assertThatThrownBy(() -> evaluator.evaluateCredit(Long.MAX_VALUE, 1, 0, PARAMS))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void rejectsInvalidParameters() {
        assertThatThrownBy(() -> new RegulatoryParameterSet(1, 0, 5, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegulatoryParameterSet(1, 1, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegulatoryParameterSet(1, 1, 101, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegulatoryParameterSet(1, 1, 5, -1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
