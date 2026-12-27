package com.solidariaplus.tellertreasury.tellertransactions.domain.reversal;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.BOARD;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.NOW;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.TELLER;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.completed;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.pending;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.EXTRAORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.LOAN_INSTALMENT;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.ORDINARY_CONTRIBUTION;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReversalTest {

    private final ReversalPolicy policy = new ReversalPolicy(Duration.ofHours(24));
    private final Transaction original =
            completed(item(SAVINGS_DEPOSIT, 500), item(ORDINARY_CONTRIBUTION, 100), item(LOAN_INSTALMENT, 50));

    private UUID itemOf(CompensationStep step) {
        int index = switch (step) {
            case SAVINGS_MOVEMENT -> 0;
            case CONTRIBUTION_PAYMENT -> 1;
            case LOAN_PAYMENT -> 2;
        };
        return original.items().items().get(index).itemId();
    }

    private Reversal request(Transaction transaction, String reason, Instant at) {
        return Reversal.request(ReversalId.random(), transaction, reason, TELLER, policy, at);
    }

    private Reversal started() {
        Reversal reversal = request(original, "Wrong amount", NOW);
        reversal.authorize(BOARD, NOW);
        reversal.start();
        return reversal;
    }

    @Test
    void plansOneStepPerAffectedLedger() {
        Reversal reversal = request(original, "Wrong amount", NOW);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.REQUESTED);
        assertThat(reversal.steps())
                .containsOnlyKeys(
                        CompensationStep.SAVINGS_MOVEMENT,
                        CompensationStep.CONTRIBUTION_PAYMENT,
                        CompensationStep.LOAN_PAYMENT)
                .containsValue(StepStatus.PENDING);
    }

    @Test
    void requiresAReasonAndAnOpenWindow() {
        assertThatThrownBy(() -> request(original, " ", NOW)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> request(original, "Late", NOW.plus(Duration.ofHours(25))))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_REVERSAL_WINDOW_EXPIRED);
        assertThatThrownBy(() -> request(pending(item(SAVINGS_DEPOSIT, 1)), "Pending", NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void theRequesterCannotAuthorize() {
        Reversal reversal = request(original, "Wrong amount", NOW);

        assertThatThrownBy(() -> reversal.authorize(TELLER, NOW))
                .extracting("code")
                .isEqualTo(DomainException.Code.SAME_PERSON_NOT_ALLOWED);
        assertThat(reversal.authorizer()).isEmpty();
    }

    @Test
    void cannotStartOrProgressWithoutAuthorization() {
        Reversal reversal = request(original, "Wrong amount", NOW);

        assertThatThrownBy(reversal::start).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> reversal.completeStep(
                        CompensationStep.LOAN_PAYMENT, itemOf(CompensationStep.LOAN_PAYMENT), NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void completesWhenEveryStepIsDoneAndToleratesRepeatedReplies() {
        Reversal reversal = started();

        reversal.completeStep(CompensationStep.SAVINGS_MOVEMENT, itemOf(CompensationStep.SAVINGS_MOVEMENT), NOW);
        reversal.completeStep(CompensationStep.SAVINGS_MOVEMENT, itemOf(CompensationStep.SAVINGS_MOVEMENT), NOW);
        reversal.completeStep(
                CompensationStep.CONTRIBUTION_PAYMENT, itemOf(CompensationStep.CONTRIBUTION_PAYMENT), NOW);
        assertThat(reversal.status()).isEqualTo(ReversalStatus.IN_PROGRESS);
        reversal.completeStep(CompensationStep.LOAN_PAYMENT, itemOf(CompensationStep.LOAN_PAYMENT), NOW);
        reversal.completeStep(CompensationStep.LOAN_PAYMENT, itemOf(CompensationStep.LOAN_PAYMENT), NOW);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.COMPLETED);
        assertThat(reversal.completedAt()).contains(NOW);
    }

    @Test
    void staysFailedEvenIfOtherStepsSucceedLater() {
        Reversal reversal = started();

        reversal.failStep(CompensationStep.LOAN_PAYMENT, itemOf(CompensationStep.LOAN_PAYMENT));
        reversal.completeStep(CompensationStep.SAVINGS_MOVEMENT, itemOf(CompensationStep.SAVINGS_MOVEMENT), NOW);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.FAILED);
        assertThat(reversal.failedStep()).contains(CompensationStep.LOAN_PAYMENT);
        assertThat(reversal.steps()).containsEntry(CompensationStep.SAVINGS_MOVEMENT, StepStatus.DONE);
    }

    @Test
    void rejectsAStepThatIsNotPartOfTheReversal() {
        Reversal reversal = Reversal.request(
                ReversalId.random(), completed(item(SAVINGS_DEPOSIT, 1)), "Wrong", TELLER, policy, NOW);
        reversal.authorize(BOARD, NOW);
        reversal.start();

        assertThatThrownBy(() -> reversal.completeStep(
                        CompensationStep.LOAN_PAYMENT, itemOf(CompensationStep.LOAN_PAYMENT), NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aStepWaitsForEveryPaymentOfItsKind() {
        Transaction dues = completed(item(ORDINARY_CONTRIBUTION, 1), item(EXTRAORDINARY_CONTRIBUTION, 2));
        Reversal reversal = request(dues, "Wrong", NOW);
        reversal.authorize(BOARD, NOW);
        reversal.start();

        reversal.completeStep(
                CompensationStep.CONTRIBUTION_PAYMENT,
                dues.items().items().get(0).itemId(),
                NOW);
        assertThat(reversal.awaits(CompensationStep.CONTRIBUTION_PAYMENT)).isTrue();
        reversal.completeStep(
                CompensationStep.CONTRIBUTION_PAYMENT,
                dues.items().items().get(1).itemId(),
                NOW);

        assertThat(reversal.status()).isEqualTo(ReversalStatus.COMPLETED);
    }
}
