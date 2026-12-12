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

import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApplyInterestCreditUseCaseTest {

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private TotalDepositsControlPort totalDeposits;
    private ApplyInterestCreditUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));
        useCase = new ApplyInterestCreditUseCase(
                idempotency, eventStore, projection, outbox, totalDeposits, new EventReplayRebuilder());
    }

    private static ApplyInterestCreditUseCase.ApplyInterestCommand command(String id, long cents) {
        return new ApplyInterestCreditUseCase.ApplyInterestCommand(
                id, ACCOUNT, MEMBER, MoneyCents.of(cents), "USD", NOW);
    }

    @Test
    void creditsTheInterestAndMovesTheControlTotal() {
        var result = useCase.execute(command("cmd-1", 250));

        assertThat(result.status()).isEqualTo("INTEREST_APPLIED");
        verify(projection).lockForUpdate(ACCOUNT);
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(250));
        verify(eventStore).append(anyList());
        verify(projection).saveProjection(any());
        verify(outbox).publish(anyList());
        assertThat(idempotency.size()).isEqualTo(1);
    }

    @Test
    void aRepeatedCommandIdIsAnsweredWithTheFirstResponseAndCreditsNothing() {
        var first = useCase.execute(command("cmd-1", 250));
        var second = useCase.execute(command("cmd-1", 250));

        assertThat(second).isEqualTo(first);
        verify(eventStore).append(anyList());
        verify(totalDeposits).adjustTotal(MEMBER, MoneyCents.of(250));
    }

    @Test
    void anUnknownAccountIsRejected() {
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(command("cmd-1", 250)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(SavingsApplicationException.Kind.ACCOUNT_NOT_FOUND));
        verify(eventStore, never()).append(anyList());
    }
}
