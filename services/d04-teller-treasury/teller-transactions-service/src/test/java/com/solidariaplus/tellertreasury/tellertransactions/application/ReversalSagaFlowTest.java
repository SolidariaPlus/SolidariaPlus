package com.solidariaplus.tellertreasury.tellertransactions.application;

import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.BOARD;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.TELLER;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.collection;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.LOAN_INSTALMENT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase.Reply;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort.Outcome;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReversalSagaFlowTest {

    private final TellerWorld world = new TellerWorld();

    private Transaction original() {
        world.openSession(1000);
        Transaction original = world.collections.record(
                collection(item(SAVINGS_DEPOSIT, 500), item(ORDINARY_CONTRIBUTION, 200), item(LOAN_INSTALMENT, 100)));
        world.events.clear();
        world.movements.clear();
        return original;
    }

    private Reversal authorized(Transaction original) {
        Reversal reversal = world.requestReversal.request(original.id(), "Wrong amount", TELLER);
        return world.authorizeReversal.authorize(reversal.id(), BOARD);
    }

    private Reply reply(Reversal reversal, Transaction original, Purpose purpose, boolean completed) {
        CompensationStep step =
                purpose.isLoan() ? CompensationStep.LOAN_PAYMENT : CompensationStep.CONTRIBUTION_PAYMENT;
        UUID payment = original.items().items().stream()
                .filter(i -> i.purpose() == purpose)
                .findFirst()
                .orElseThrow()
                .itemId();
        return new Reply(
                UUID.randomUUID(), "Reply", reversal.id(), step, payment, completed, completed ? null : "BLOCKED");
    }

    private Transaction reversalTransaction() {
        return world.transactions.values().stream()
                .filter(t -> t.kind() == TransactionKind.REVERSAL)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void asksTheBoardForAuthorization() {
        Transaction original = original();

        world.requestReversal.request(original.id(), "Wrong amount", TELLER);

        assertThat(world.eventNames()).containsExactly("AuthorizationRequested");
        assertThatThrownBy(() -> world.requestReversal.request(original.id(), "Again", TELLER))
                .extracting("code")
                .isEqualTo(DomainException.Code.CONCURRENT_MODIFICATION);
    }

    @Test
    void theRequesterCannotAuthorize() {
        Transaction original = original();
        Reversal reversal = world.requestReversal.request(original.id(), "Wrong", TELLER);

        assertThatThrownBy(() -> world.authorizeReversal.authorize(reversal.id(), TELLER))
                .extracting("code")
                .isEqualTo(DomainException.Code.SAME_PERSON_NOT_ALLOWED);
        assertThat(world.movements).isEmpty();
    }

    @Test
    void undoesEveryEffectAndCompletes() {
        Transaction original = original();

        Reversal reversal = authorized(original);
        assertThat(world.movements).extracting("direction").hasToString("[OUT]");
        assertThat(world.eventNames()).containsSequence("ContributionPaymentReversed", "LoanPaymentReversed");
        var contribution = reply(reversal, original, ORDINARY_CONTRIBUTION, true);
        world.replies.apply(contribution);
        world.replies.apply(contribution);
        assertThat(reversal.status()).isEqualTo(ReversalStatus.IN_PROGRESS);
        world.replies.apply(reply(reversal, original, LOAN_INSTALMENT, true));

        assertThat(reversal.status()).isEqualTo(ReversalStatus.COMPLETED);
        assertThat(original.status()).isEqualTo(TransactionStatus.REVERSED);
        assertThat(reversalTransaction().folio()).map(Object::toString).contains("001-000002");
        assertThat(world.eventNames()).containsSequence("CashTransactionRecorded", "ReversalCompleted");
        assertThat(world.audit).extracting("action").containsExactly("REVERSAL_AUTHORIZED");
    }

    @Test
    void endsInAnExplicitFailedStateWithAnAlert() {
        Transaction original = original();
        Reversal reversal = authorized(original);

        world.replies.apply(reply(reversal, original, LOAN_INSTALMENT, false));
        world.replies.apply(reply(reversal, original, ORDINARY_CONTRIBUTION, true));

        assertThat(reversal.status()).isEqualTo(ReversalStatus.FAILED);
        assertThat(original.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(reversalTransaction().status()).isEqualTo(TransactionStatus.FAILED);
        assertThat(world.eventNames()).containsOnlyOnce("ReversalFailed").doesNotContain("ReversalCompleted");
    }

    @Test
    void dispatchesNothingWhenTheSavingsCompensationIsRejected() {
        Transaction original = original();
        world.answer = new Outcome.Rejected("INSUFFICIENT_FUNDS");

        Reversal reversal = authorized(original);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.FAILED);
        assertThat(world.eventNames()).containsExactly("AuthorizationRequested", "ReversalFailed");
    }

    @Test
    void retriesAnUnansweredCompensationUntilItSucceeds() {
        Transaction original = original();
        world.answer = new Outcome.NoAnswer();
        Reversal reversal = authorized(original);
        assertThat(world.eventNames()).containsExactly("AuthorizationRequested");

        world.answer = null;
        world.resolver.resolve();

        assertThat(reversal.awaits(CompensationStep.SAVINGS_MOVEMENT)).isFalse();
        assertThat(world.eventNames()).contains("ContributionPaymentReversed", "LoanPaymentReversed");
    }

    @Test
    void failsTheReversalAfterTheLastAttempt() {
        Transaction original = original();
        world.answer = new Outcome.NoAnswer();
        Reversal reversal = authorized(original);

        world.resolver.resolve();
        world.resolver.resolve();

        assertThat(reversal.status()).isEqualTo(ReversalStatus.FAILED);
        assertThat(world.eventNames()).containsOnlyOnce("ReversalFailed");
    }

    @Test
    void completesAtOnceWhenOnlySavingsWereAffected() {
        world.openSession(0);
        Transaction original = world.collections.record(collection(item(SAVINGS_DEPOSIT, 500)));

        Reversal reversal = authorized(original);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.COMPLETED);
        assertThat(original.status()).isEqualTo(TransactionStatus.REVERSED);
    }
}
