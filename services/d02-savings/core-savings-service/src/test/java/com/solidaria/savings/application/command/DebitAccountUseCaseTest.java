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
import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DebitAccountUseCaseTest {

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private TotalDepositsControlPort totalDeposits;
    private EligibilityReplicaPort replica;
    private RegulatoryParameterPort parameters;
    private DebitAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        replica = mock(EligibilityReplicaPort.class);
        parameters = mock(RegulatoryParameterPort.class);
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));
        when(totalDeposits.readTotalDepositsCents(MEMBER)).thenReturn(MoneyCents.of(5_000));
        when(parameters.readCurrentParameters()).thenReturn(ApplicationFixtures.relaxedParameters());
        when(replica.readSnapshot(MEMBER)).thenReturn(ApplicationFixtures.eligible());
        when(replica.lastHeartbeat(MEMBER)).thenReturn(Optional.of(Instant.now()));
        useCase = new DebitAccountUseCase(
                idempotency,
                eventStore,
                projection,
                outbox,
                totalDeposits,
                new EligibilityPolicy(),
                replica,
                new EventReplayRebuilder(),
                parameters,
                new PrudentialLimitEvaluator());
    }

    private static DebitAccountUseCase.DebitAccountCommand debit(String key, long cents) {
        return new DebitAccountUseCase.DebitAccountCommand(
                key, ACCOUNT, MEMBER, MoneyCents.of(cents), "USD", "WITHDRAWAL", NOW);
    }

    @Test
    void debitsAndLowersTheControlTotalAndStagesANegativeMovement() {
        var result = useCase.execute(debit("key-1", 500));

        assertThat(result.status()).isEqualTo("DEBITED");
        verify(projection).lockForUpdate(ACCOUNT);
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(-500));
        verify(eventStore).append(anyList());
        verify(projection).saveProjection(any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OutboxEvent>> staged = ArgumentCaptor.forClass(List.class);
        verify(outbox).publish(staged.capture());
        assertThat(((MovementRecordedDto) staged.getValue().get(0)).amount()).isEqualTo(MoneyCents.of(-500));
    }

    @Test
    void aRepeatedKeyDebitsOnce() {
        var first = useCase.execute(debit("key-1", 500));
        var second = useCase.execute(debit("key-1", 500));

        assertThat(second).isEqualTo(first);
        verify(eventStore).append(anyList());
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(-500));
    }

    @Test
    void rejectsWhenTheBalanceIsNotEnough() {
        assertThatThrownBy(() -> useCase.execute(debit("key-1", 5_001)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.INSUFFICIENT_FUNDS));
        verify(eventStore, never()).append(anyList());
        verify(totalDeposits, never()).adjustTotal(any(), any());
    }

    @Test
    void failsClosedWithoutAnEligibilityRecord() {
        when(replica.readSnapshot(MEMBER)).thenReturn(null);

        assertThatThrownBy(() -> useCase.execute(debit("key-1", 100)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.MEMBER_NOT_ELIGIBLE));
        verify(eventStore, never()).append(anyList());
    }

    @Test
    void failsClosedWhenTheHeartbeatIsStale() {
        when(replica.lastHeartbeat(MEMBER)).thenReturn(Optional.of(Instant.now().minusSeconds(3_600)));

        assertThatThrownBy(() -> useCase.execute(debit("key-1", 100)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.MEMBER_NOT_ELIGIBLE));
    }

    @Test
    void failsClosedWhenTheMemberCannotTransact() {
        when(replica.readSnapshot(MEMBER))
                .thenReturn(new com.solidaria.savings.domain.MemberEligibilitySnapshot(MEMBER, false, 2));

        assertThatThrownBy(() -> useCase.execute(debit("key-1", 100))).isInstanceOf(SavingsApplicationException.class);
    }

    @Test
    void aWithdrawalAboveTheCapIsNotAppliedAndStagesLimitBreachPrevented() {
        when(parameters.readCurrentParameters()).thenReturn(ApplicationFixtures.strictParameters());
        when(totalDeposits.readTotalDepositsCents(MEMBER)).thenReturn(MoneyCents.of(10_000));
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));

        // the cap is 5 % of 100.00, that is 5.00
        var result = useCase.execute(debit("key-1", 1_000));

        assertThat(result.status()).isEqualTo("LIMIT_BREACH_PREVENTED");
        verify(eventStore, never()).append(anyList());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OutboxEvent>> staged = ArgumentCaptor.forClass(List.class);
        verify(outbox).publish(staged.capture());
        assertThat(((LimitBreachPreventedDto) staged.getValue().get(0)).regulationCode())
                .isEqualTo("N-03");
    }
}
