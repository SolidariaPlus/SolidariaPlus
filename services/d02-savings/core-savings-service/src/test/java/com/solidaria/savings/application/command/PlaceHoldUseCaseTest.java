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
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.HoldRepository;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlaceHoldUseCaseTest {

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private HoldRepository holds;
    private PlaceHoldUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        holds = mock(HoldRepository.class);
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));
        useCase = new PlaceHoldUseCase(idempotency, eventStore, projection, outbox, holds, new EventReplayRebuilder());
    }

    private static PlaceHoldUseCase.PlaceHoldCommand hold(String key, String holdId, long cents) {
        return new PlaceHoldUseCase.PlaceHoldCommand(
                key,
                ACCOUNT,
                MEMBER,
                holdId,
                HoldType.COLLATERAL,
                MoneyCents.of(cents),
                NOW.plusSeconds(3_600),
                "LOAN",
                NOW);
    }

    @Test
    void placesTheHoldAndStagesTheAudit() {
        var result = useCase.execute(hold("key-1", "hold-1", 1_000));

        assertThat(result.status()).isEqualTo("HELD");
        assertThat(result.holdId()).isEqualTo("hold-1");
        verify(projection).lockForUpdate(ACCOUNT);
        verify(holds).save(any());
        verify(eventStore).append(anyList());
        verify(projection).saveProjection(any());
        verify(outbox).publish(anyList());
    }

    @Test
    void aRepeatedKeyAnswersTheFirstResponseAndPlacesNothingMore() {
        var first = useCase.execute(hold("key-1", "hold-1", 1_000));
        var second = useCase.execute(hold("key-1", "hold-1", 1_000));

        assertThat(second).isEqualTo(first);
        verify(eventStore).append(anyList());
        verify(holds).save(any());
    }

    @Test
    void aHoldAboveTheAvailableBalanceIsRejected() {
        assertThatThrownBy(() -> useCase.execute(hold("key-1", "hold-1", 5_001)))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.INSUFFICIENT_FUNDS));
        verify(eventStore, never()).append(anyList());
        verify(holds, never()).save(any());
    }

    @Test
    void anAccountOfAnotherMemberIsRejected() {
        var other = new PlaceHoldUseCase.PlaceHoldCommand(
                "key-1",
                ACCOUNT,
                "someone-else",
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(10),
                NOW.plusSeconds(60),
                "LOAN",
                NOW);

        assertThatThrownBy(() -> useCase.execute(other))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.VALIDATION_FAILED));
    }
}
