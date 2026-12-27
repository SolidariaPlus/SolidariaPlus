package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.cents;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.LOAN_INSTALMENT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.LOAN_PAYOFF;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_WITHDRAWAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionItemsTest {

    @Test
    void acceptsCashEqualToTheSumOfTheItems() {
        TransactionItems items = TransactionItems.collection(
                List.of(item(LOAN_INSTALMENT, 10662), item(ORDINARY_CONTRIBUTION, 2000)), cents(12662));

        assertThat(items.total()).isEqualTo(cents(12662));
        assertThat(items.direction()).isEqualTo(Direction.IN);
        assertThat(items.includes(Ledger.LOAN)).isTrue();
        assertThat(items.includes(Ledger.SAVINGS)).isFalse();
    }

    @Test
    void rejectsCashDifferentFromTheSum() {
        assertThatThrownBy(() -> TransactionItems.collection(List.of(item(SAVINGS_DEPOSIT, 100)), cents(99)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_ITEMS_TOTAL_MISMATCH);
    }

    @Test
    void rejectsEmptyMixedOrDoubleSavingsOperations() {
        assertThatThrownBy(() -> new TransactionItems(List.of())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() ->
                        new TransactionItems(List.of(item(SAVINGS_WITHDRAWAL, 1), item(ORDINARY_CONTRIBUTION, 1))))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new TransactionItems(List.of(item(SAVINGS_DEPOSIT, 1), item(SAVINGS_DEPOSIT, 1))))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> TransactionItems.collection(List.of(item(SAVINGS_WITHDRAWAL, 1)), cents(1)))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void requiresALoanOnlyForLoanPurposes() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> new TransactionItem(id, LOAN_PAYOFF, cents(1), null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new TransactionItem(id, SAVINGS_DEPOSIT, cents(1), id))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new TransactionItem(id, SAVINGS_DEPOSIT, cents(0), null))
                .isInstanceOf(DomainException.class);
    }
}
