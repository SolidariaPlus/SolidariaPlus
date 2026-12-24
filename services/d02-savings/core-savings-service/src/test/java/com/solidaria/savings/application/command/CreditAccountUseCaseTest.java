package com.solidaria.savings.application.command;

import static com.solidaria.savings.support.ApplicationFixtures.ACCOUNT;
import static com.solidaria.savings.support.ApplicationFixtures.MEMBER;
import static com.solidaria.savings.support.ApplicationFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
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
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.ConcurrencyFailureException;

class CreditAccountUseCaseTest {

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private TotalDepositsControlPort totalDeposits;
    private CreditAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));
        totalDeposits = mock(TotalDepositsControlPort.class);
        useCase = new CreditAccountUseCase(
                idempotency,
                eventStore,
                projection,
                outbox,
                new EventReplayRebuilder(),
                totalDeposits,
                ApplicationFixtures.parameters(),
                new PrudentialLimitEvaluator());
    }

    private static CreditAccountUseCase.CreditAccountCommand credit(String key, long cents) {
        return new CreditAccountUseCase.CreditAccountCommand(
                key, ACCOUNT, MEMBER, MoneyCents.of(cents), "USD", "DEPOSIT", NOW);
    }

    @Test
    void commitsEventProjectionIdempotencyAndOutboxTogether() {
        var result = useCase.execute(credit("key-1", 1_000));

        assertThat(result.status()).isEqualTo("CREDITED");
        assertThat(result.accountId()).isEqualTo(ACCOUNT);
        verify(projection).lockForUpdate(ACCOUNT);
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
    void aCreditUpToTheResuThresholdIsAccepted() {
        var result = useCase.execute(credit("key-1", 995_000));

        assertThat(result.status()).isEqualTo("CREDITED");
    }

    @Test
    void aCreditOverTheResuThresholdIsRejectedAndOnlyTheBreachEventIsStaged() {
        when(totalDeposits.lockAndGetTotalCents()).thenReturn(100_000_000L);

        assertThatThrownBy(() -> useCase.execute(credit("key-resu", 1_000_000)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.LIMIT_BREACH));

        verify(outbox).publish(any(LimitBreachPreventedDto.class));
        verify(eventStore, never()).append(anyList());
        verify(projection, never()).saveProjection(any());
        verify(totalDeposits, never()).add(anyLong());
        assertThat(idempotency.size()).isZero();
    }

    @Test
    void theCurrentStateIsUsedWithoutReplayingTheHistory() {
        SavingsAccount current = SavingsAccount.restore(
                ACCOUNT, MEMBER, MoneyCents.of(5_000), MoneyCents.of(0), AccountStatus.ACTIVE, 2, List.of());
        when(projection.loadCurrent(ACCOUNT)).thenReturn(Optional.of(current));

        useCase.execute(credit("key-current", 1_000));

        verify(eventStore, never()).loadEvents(ACCOUNT);
        assertThat(current.getBalanceCents()).isEqualTo(MoneyCents.of(6_000));
    }

    @Test
    void depositsThatShrinkBetweenTheChecksRollTheCreditBack() {
        when(totalDeposits.totalCents()).thenReturn(100_000_000L);
        when(totalDeposits.lockAndGetTotalCents()).thenReturn(12_000_000L);

        assertThatThrownBy(() -> useCase.execute(credit("key-race", 900_000)))
                .isInstanceOf(ConcurrencyFailureException.class);
        verify(totalDeposits, never()).add(anyLong());
    }

    @Test
    void aSuccessfulCreditAddsItsAmountToTheTotalDeposits() {
        useCase.execute(credit("key-total", 1_000));

        verify(totalDeposits).add(1_000);
    }
}
