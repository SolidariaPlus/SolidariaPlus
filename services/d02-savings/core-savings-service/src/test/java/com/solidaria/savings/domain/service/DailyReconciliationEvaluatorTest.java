package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class DailyReconciliationEvaluatorTest {

    private final DailyReconciliationEvaluator evaluator = new DailyReconciliationEvaluator();
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    @Test
    void verifyParityReturnsTrueWhenBalanced() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        boolean parity = evaluator.verifyParity(account, MoneyCents.of(5000));
        assertThat(parity).isTrue();
    }

    @Test
    void verifyParityReturnsFalseWhenExpectedBalanceMismatch() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        boolean parity = evaluator.verifyParity(account, MoneyCents.of(6000));
        assertThat(parity).isFalse();
    }

    @Test
    void verifyParityReturnsFalseAfterCreditWithoutLedgerUpdate() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new AccountCreditedEvent("acc-1", "member-1", MoneyCents.of(1000), "USD", "DESC", "idem-1", NOW));

        boolean parity = evaluator.verifyParity(account, MoneyCents.of(5000));
        assertThat(parity).isFalse();
    }

    @Test
    void verifyParityReturnsTrueAfterFullReconciliation() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));
        account.apply(new AccountCreditedEvent("acc-1", "member-1", MoneyCents.of(1000), "USD", "DESC", "idem-1", NOW));

        boolean parity = evaluator.verifyParity(account, MoneyCents.of(6000));
        assertThat(parity).isTrue();
    }

    @Test
    void verifyParityThrowsOnNullAccount() {
        assertThatThrownBy(() -> evaluator.verifyParity(null, MoneyCents.of(5000)))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void verifyParityThrowsOnNullExpectedBalance() {
        SavingsAccount account = new SavingsAccount();
        account.apply(
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> evaluator.verifyParity(account, null)).isInstanceOf(NullPointerException.class);
    }
}
