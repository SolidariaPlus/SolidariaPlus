package com.solidaria.savings.application.command;

import static com.solidaria.savings.support.ApplicationFixtures.ACCOUNT;
import static com.solidaria.savings.support.ApplicationFixtures.MEMBER;
import static com.solidaria.savings.support.ApplicationFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.LimitBreachPreventedDto;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CreditAccountUseCaseTest {

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private TotalDepositsControlPort totalDeposits;
    private RegulatoryParameterPort parameters;
    private CreditAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        parameters = mock(RegulatoryParameterPort.class);
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));
        when(totalDeposits.readTotalDepositsCents(MEMBER)).thenReturn(MoneyCents.of(5_000));
        when(parameters.readCurrentParameters()).thenReturn(ApplicationFixtures.relaxedParameters());
        useCase = new CreditAccountUseCase(
                idempotency,
                eventStore,
                projection,
                outbox,
                totalDeposits,
                new EligibilityPolicy(),
                new EventReplayRebuilder(),
                parameters,
                new PrudentialLimitEvaluator());
    }

    private static CreditAccountUseCase.CreditAccountCommand credit(String key, long cents) {
        return new CreditAccountUseCase.CreditAccountCommand(
                key, ACCOUNT, MEMBER, MoneyCents.of(cents), "USD", "DEPOSIT", NOW);
    }

    @Test
    void commitsEventProjectionControlTotalIdempotencyAndOutboxTogether() {
        var result = useCase.execute(credit("key-1", 1_000));

        assertThat(result.status()).isEqualTo("CREDITED");
        assertThat(result.accountId()).isEqualTo(ACCOUNT);
        verify(projection).lockForUpdate(ACCOUNT);
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(1_000));
        verify(eventStore).append(anyList());
        verify(projection).saveProjection(any());
        assertThat(idempotency.size()).isEqualTo(1);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OutboxEvent>> staged = ArgumentCaptor.forClass(List.class);
        verify(outbox).publish(staged.capture());
        assertThat(staged.getValue()).hasSize(2);
        MovementRecordedDto movement = (MovementRecordedDto) staged.getValue().get(0);
        assertThat(movement.movementId()).isEqualTo(result.movementId());
        assertThat(movement.amount()).isEqualTo(MoneyCents.of(1_000));
    }

    @Test
    void aRepeatedKeyReturnsTheFirstResponseAndChangesNothing() {
        var first = useCase.execute(credit("key-1", 1_000));
        var second = useCase.execute(credit("key-1", 1_000));

        assertThat(second).isEqualTo(first);
        verify(eventStore).append(anyList());
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(1_000));
        verify(outbox).publish(anyList());
    }

    @Test
    void theSameKeyForAnotherAmountIsAClientError() {
        useCase.execute(credit("key-1", 1_000));

        assertThatThrownBy(() -> useCase.execute(credit("key-1", 2_000)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.IDEMPOTENCY_KEY_REUSED));
    }

    @Test
    void anUnknownAccountIsRejectedBeforeAnythingIsWritten() {
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(credit("key-1", 1_000)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.ACCOUNT_NOT_FOUND));
        verify(eventStore, never()).append(anyList());
        verify(outbox, never()).publish(anyList());
    }

    @Test
    void anAccountOfAnotherMemberIsRejected() {
        var other = new CreditAccountUseCase.CreditAccountCommand(
                "key-1", ACCOUNT, "33333333-3333-3333-3333-333333333333", MoneyCents.of(10), "USD", "DEPOSIT", NOW);

        assertThatThrownBy(() -> useCase.execute(other))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.VALIDATION_FAILED));
    }

    @Test
    void aCreditAboveTheCapIsNotAppliedAndStagesLimitBreachPrevented() {
        when(parameters.readCurrentParameters()).thenReturn(ApplicationFixtures.strictParameters());
        when(totalDeposits.readTotalDepositsCents(MEMBER)).thenReturn(MoneyCents.of(100_000));

        // 5 % of 1,000.00 is 50.00; a credit of 60.00 breaks N-03
        var result = useCase.execute(credit("key-1", 6_000));

        assertThat(result.status()).isEqualTo("LIMIT_BREACH_PREVENTED");
        verify(eventStore, never()).append(anyList());
        verify(totalDeposits, never()).adjustTotal(any(), any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OutboxEvent>> staged = ArgumentCaptor.forClass(List.class);
        verify(outbox).publish(staged.capture());
        LimitBreachPreventedDto breach =
                (LimitBreachPreventedDto) staged.getValue().get(0);
        assertThat(breach.regulationCode()).isEqualTo("N-03");
        // A retry gets the same answer, and the breach is not staged twice
        assertThat(useCase.execute(credit("key-1", 6_000))).isEqualTo(result);
        verify(outbox).publish(anyList());
    }

    @Test
    void aCreditThatPassesTheResuThresholdIsNotApplied() {
        when(parameters.readCurrentParameters()).thenReturn(ApplicationFixtures.strictParameters());
        when(totalDeposits.readTotalDepositsCents(MEMBER)).thenReturn(MoneyCents.of(99_999_000));

        var result = useCase.execute(credit("key-1", 2_000));

        assertThat(result.status()).isEqualTo("LIMIT_BREACH_PREVENTED");
        assertThat(result.message()).contains("RESU");
    }
}
