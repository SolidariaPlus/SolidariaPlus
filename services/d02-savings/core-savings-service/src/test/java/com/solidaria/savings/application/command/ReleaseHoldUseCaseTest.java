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
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.ApplicationFixtures;
import com.solidaria.savings.support.ApplicationFixtures.InMemoryIdempotencyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReleaseHoldUseCaseTest {

    private static final Hold ACTIVE =
            new Hold("hold-1", ACCOUNT, HoldType.COLLATERAL, MoneyCents.of(1_000), NOW.plusSeconds(3_600));

    private InMemoryIdempotencyStore idempotency;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private HoldRepository holds;
    private ReleaseHoldUseCase useCase;

    @BeforeEach
    void setUp() {
        idempotency = new InMemoryIdempotencyStore();
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        holds = mock(HoldRepository.class);
        List<DomainEvent> history = new ArrayList<>(ApplicationFixtures.history(5_000));
        history.add(new HoldPlacedEvent(
                ACCOUNT,
                MEMBER,
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1_000),
                NOW.plusSeconds(3_600),
                "LOAN",
                "k0",
                NOW));
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(history);
        when(holds.findById("hold-1")).thenReturn(Optional.of(ACTIVE));
        useCase =
                new ReleaseHoldUseCase(idempotency, eventStore, projection, outbox, holds, new EventReplayRebuilder());
    }

    private static ReleaseHoldUseCase.ReleaseHoldCommand release(String key) {
        return new ReleaseHoldUseCase.ReleaseHoldCommand(key, ACCOUNT, MEMBER, "hold-1", NOW);
    }

    @Test
    void releasesTheHold() {
        var result = useCase.execute(release("key-1"));

        assertThat(result.status()).isEqualTo("RELEASED");
        assertThat(result.message()).isEqualTo("Hold released successfully");
        verify(holds).save(any());
        verify(eventStore).append(anyList());
        verify(projection).saveProjection(any());
        verify(outbox).publish(anyList());
    }

    @Test
    void aRepeatedKeyReleasesOnce() {
        var first = useCase.execute(release("key-1"));
        var second = useCase.execute(release("key-1"));

        assertThat(second).isEqualTo(first);
        verify(eventStore).append(anyList());
    }

    @Test
    void anAlreadyReleasedHoldIsAnsweredWithoutChangingAnything() {
        when(holds.findById("hold-1")).thenReturn(Optional.of(ACTIVE.markAsReleased()));

        var result = useCase.execute(release("key-2"));

        assertThat(result.message()).isEqualTo("Hold was already released");
        verify(eventStore, never()).append(anyList());
    }

    @Test
    void anUnknownHoldIsNotFound() {
        when(holds.findById("hold-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(release("key-3")))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.HOLD_NOT_FOUND));
    }

    @Test
    void closingALoanReleasesItsCollateral() {
        when(holds.findActiveCollateralByLoan("hold-1")).thenReturn(Optional.of(ACTIVE));

        var result =
                useCase.releaseCollateralOfClosedLoan(new ReleaseHoldUseCase.LoanClosedCommand("hold-1", MEMBER, NOW));

        assertThat(result.status()).isEqualTo("RELEASED");
        verify(holds).save(any());
        // The redelivery of LoanClosed finds the same key already answered
        assertThat(useCase.releaseCollateralOfClosedLoan(
                                new ReleaseHoldUseCase.LoanClosedCommand("hold-1", MEMBER, NOW))
                        .status())
                .isEqualTo("RELEASED");
        verify(eventStore).append(anyList());
    }

    @Test
    void aLoanWithoutCollateralHasNothingToRelease() {
        when(holds.findActiveCollateralByLoan("loan-9")).thenReturn(Optional.empty());

        var result =
                useCase.releaseCollateralOfClosedLoan(new ReleaseHoldUseCase.LoanClosedCommand("loan-9", MEMBER, NOW));

        assertThat(result.status()).isEqualTo("NOTHING_TO_RELEASE");
        verify(eventStore, never()).append(anyList());
    }
}
