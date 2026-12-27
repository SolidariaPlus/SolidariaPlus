package com.solidariaplus.tellertreasury.tellertransactions.application;

import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.collection;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.LOAN_INSTALMENT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_WITHDRAWAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CollectionTest {

    private final TellerWorld world = new TellerWorld();

    @Test
    void recordsACombinedCollectionAndPublishesEachPurpose() {
        world.openSession(0);

        Transaction receipt = world.collections.record(collection(
                item(SAVINGS_DEPOSIT, 10662), item(ORDINARY_CONTRIBUTION, 2000), item(LOAN_INSTALMENT, 500)));

        assertThat(receipt.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(receipt.folio()).map(Object::toString).contains("001-000001");
        assertThat(receipt.verificationCode()).isPresent();
        assertThat(world.movements).extracting(m -> m.amount().value()).containsExactly(10662L);
        assertThat(world.eventNames())
                .containsExactly("CashTransactionRecorded", "ContributionPaymentReceived", "LoanPaymentReceived");
    }

    @Test
    void doesNotCallTheAccountServiceWithoutSavings() {
        world.openSession(0);

        world.collections.record(collection(item(ORDINARY_CONTRIBUTION, 2000)));

        assertThat(world.movements).isEmpty();
    }

    @Test
    void aRepeatedRequestReturnsTheSameReceipt() {
        world.openSession(0);
        var command = collection(item(SAVINGS_DEPOSIT, 100));

        Transaction first = world.collections.deposit(command);
        Transaction second = world.collections.deposit(command);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(world.movements).hasSize(1);
        assertThat(world.transactions).hasSize(1);
    }

    @Test
    void aDepositHasExactlyOneSavingsItem() {
        world.openSession(0);

        assertThatThrownBy(() -> world.collections.deposit(collection(item(ORDINARY_CONTRIBUTION, 1))))
                .isInstanceOf(DomainException.class);
        assertThat(world.transactions).isEmpty();
    }

    @Test
    void needsAnOpenSessionAndAMatchingTotal() {
        assertThatThrownBy(() -> world.collections.record(collection(item(SAVINGS_DEPOSIT, 100))))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SESSION_NOT_OPEN);
        world.openSession(0);
        assertThatThrownBy(() -> world.collections.record(collection(item(SAVINGS_WITHDRAWAL, 100))))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aRejectedMovementFailsTheTransactionWithoutFolio() {
        world.openSession(0);
        world.answer = new SavingsAccountPort.Outcome.Rejected("ACCOUNT_CLOSED");

        assertThatThrownBy(() -> world.collections.record(collection(item(SAVINGS_DEPOSIT, 100))))
                .extracting("code")
                .isEqualTo(DomainException.Code.MEMBER_NOT_ELIGIBLE);
        assertThat(world.transactions.values())
                .extracting(Transaction::status)
                .containsExactly(TransactionStatus.FAILED);
        assertThat(world.events).isEmpty();
    }

    @Test
    void foliosStayConsecutiveWhenACompletionRollsBack() {
        world.openSession(0);
        world.failSigning = true;
        var command = collection(item(ORDINARY_CONTRIBUTION, 1));

        assertThatThrownBy(() -> world.collections.record(command)).isInstanceOf(IllegalStateException.class);
        world.failSigning = false;
        var folios = IntStream.range(0, 50)
                .mapToObj(i -> world.collections
                        .record(collection(item(ORDINARY_CONTRIBUTION, 1)))
                        .folio()
                        .orElseThrow()
                        .sequence())
                .toList();

        assertThat(folios)
                .containsExactlyElementsOf(
                        IntStream.rangeClosed(1, 50).mapToObj(Long::valueOf).toList());
    }
}
