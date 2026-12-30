package com.solidariaplus.tellertreasury.tellertransactions.application;

import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.collection;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort.Outcome;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort.ResolverOutcome;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashFlow;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCash;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolverTest {

    private final TellerWorld world = new TellerWorld();

    private Transaction unresolved() {
        world.openSession(0);
        world.answer = new Outcome.NoAnswer();
        return world.collections.record(collection(item(SAVINGS_DEPOSIT, 100)));
    }

    @Test
    void anUnansweredMovementStaysUnresolvedAndBlocksClosing() {
        Transaction transaction = unresolved();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.UNRESOLVED);
        assertThat(transaction.folio()).isEmpty();
        assertThat(world.events).isEmpty();
        assertThatThrownBy(() -> SessionCash.of(
                                transaction.total(),
                                world.transactions.values().stream()
                                        .map(CashFlow::of)
                                        .toList())
                        .ensureClosable())
                .isInstanceOf(DomainException.class);
    }

    @Test
    void theTellerRepeatingTheRequestSendsAMovementThatNeverArrived() {
        Transaction transaction = unresolved();
        world.answer = null;
        var repeated = collection(transaction.idempotencyKey(), item(SAVINGS_DEPOSIT, 100));

        Transaction settled = world.collections.record(repeated);

        assertThat(settled.id()).isEqualTo(transaction.id());
        assertThat(settled.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(world.recorded).containsOnlyKeys(transaction.idempotencyKey());
        assertThat(world.transactions).hasSize(1);
    }

    @Test
    void theTellerSendsAnUnansweredOperationAgainByItsIdentifier() {
        Transaction transaction = unresolved();
        world.answer = null;

        Transaction settled = world.resend.resend(transaction.id(), TellerWorld.TELLER);

        assertThat(settled.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(world.recorded).containsOnlyKeys(transaction.idempotencyKey());
        assertThat(world.transactions).hasSize(1);
    }

    @Test
    void resendingNeverAppliesAMovementTwice() {
        Transaction transaction = unresolved();
        UUID applied = UUID.randomUUID();
        world.recorded.put(transaction.idempotencyKey(), applied);
        world.answer = null;

        world.resend.resend(transaction.id(), TellerWorld.TELLER);
        Transaction again = world.resend.resend(transaction.id(), TellerWorld.TELLER);

        assertThat(again.movementId()).contains(applied);
        assertThat(world.movements).hasSize(1);
        assertThat(world.eventNames()).containsExactly("CashTransactionRecorded");
    }

    @Test
    void aTellerCannotResendTheOperationOfAnother() {
        Transaction transaction = unresolved();
        world.answer = null;

        assertThatThrownBy(() -> world.resend.resend(transaction.id(), new Subject("teller-2")))
                .extracting("code")
                .isEqualTo(DomainException.Code.NOT_FOUND);
        assertThat(transaction.status()).isEqualTo(TransactionStatus.UNRESOLVED);
    }

    @Test
    void aRejectedResendFailsTheOperationAndSaysSo() {
        Transaction transaction = unresolved();
        world.answer = new Outcome.Rejected("ACCOUNT_CLOSED");

        assertThatThrownBy(() -> world.resend.resend(transaction.id(), TellerWorld.TELLER))
                .extracting("code")
                .isEqualTo(DomainException.Code.MEMBER_NOT_ELIGIBLE);
        assertThat(transaction.status()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    void completesExactlyOnceWhenTheMovementWasApplied() {
        Transaction transaction = unresolved();
        UUID applied = UUID.randomUUID();
        world.recorded.put(transaction.idempotencyKey(), applied);
        world.answer = null;

        world.resolver.resolve();
        world.resolver.resolve();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(transaction.movementId()).contains(applied);
        assertThat(world.movements).hasSize(1);
        assertThat(world.eventNames()).containsExactly("CashTransactionRecorded");
        assertThat(world.attempts).containsExactly(ResolverOutcome.RECORDED);
    }

    @Test
    void retriesWithTheSameKeyWhenTheMovementIsUnknown() {
        Transaction transaction = unresolved();
        world.resolver.resolve();
        world.answer = null;

        world.resolver.resolve();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(world.movements).extracting("idempotencyKey").containsOnly(transaction.idempotencyKey());
        assertThat(world.attempts).containsExactly(ResolverOutcome.NO_ANSWER, ResolverOutcome.RECORDED);
    }

    @Test
    void failsARejectedMovement() {
        Transaction transaction = unresolved();
        world.answer = new Outcome.Rejected("ACCOUNT_CLOSED");

        world.resolver.resolve();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.FAILED);
        assertThat(world.attempts).containsExactly(ResolverOutcome.REJECTED);
    }

    @Test
    void picksUpAPendingIntentOnlyAfterThirtySeconds() {
        world.openSession(0);
        world.failSigning = true;
        var command = collection(item(ORDINARY_CONTRIBUTION, 1));
        assertThatThrownBy(() -> world.collections.record(command)).isInstanceOf(IllegalStateException.class);
        world.failSigning = false;
        Transaction pending = world.transactions.values().iterator().next();
        // The fake does not roll back the aggregate, only the folio and the outbox
        assertThat(pending.status()).isEqualTo(TransactionStatus.PENDING);

        world.resolver.resolve();
        assertThat(pending.status()).isEqualTo(TransactionStatus.PENDING);
        world.now = world.now.plusSeconds(31);
        world.resolver.resolve();

        assertThat(pending.status()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void oneFailingTransactionDoesNotStopTheRest() {
        Transaction first = unresolved();
        Transaction second = world.collections.record(collection(item(SAVINGS_DEPOSIT, 5)));
        world.answer = null;
        world.unsignable = first.id();

        assertThatThrownBy(world.resolver::resolve).isInstanceOf(IllegalStateException.class);

        assertThat(second.status()).isEqualTo(TransactionStatus.COMPLETED);
    }
}
