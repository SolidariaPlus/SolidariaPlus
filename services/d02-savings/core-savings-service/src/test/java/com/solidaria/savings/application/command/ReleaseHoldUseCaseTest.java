package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.HoldRepository;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.exception.HoldAlreadyReleasedException;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReleaseHoldUseCaseTest {

    private IdempotencyStorePort idempotencyStore;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private HoldRepository holdRepository;
    private EventReplayRebuilder replay;
    private ReleaseHoldUseCase useCase;

    private static final Instant NOW = Instant.now();

    @BeforeEach
    void setUp() {
        idempotencyStore = mock(IdempotencyStorePort.class);
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        holdRepository = mock(HoldRepository.class);
        replay = mock(EventReplayRebuilder.class);
        useCase = new ReleaseHoldUseCase(idempotencyStore, eventStore, projection, outbox, holdRepository, replay);
    }

    @Test
    void releasesHoldSuccessfully() {
        ReleaseHoldUseCase.ReleaseHoldCommand command =
                new ReleaseHoldUseCase.ReleaseHoldCommand("idem-1", "acc-1", "member-1", "hold-1", NOW);

        AccountOpenedEvent openedEvent =
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE);
        Hold hold = new Hold("hold-1", "acc-1", HoldType.COLLATERAL, MoneyCents.of(1000), NOW.plusSeconds(3600));
        com.solidaria.savings.domain.SavingsAccount activeAccount = new com.solidaria.savings.domain.SavingsAccount();
        activeAccount.apply(openedEvent);
        activeAccount.apply(new HoldPlacedEvent(
                "acc-1",
                "member-1",
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                "idem-hold",
                NOW));

        when(idempotencyStore.exists("idem-1")).thenReturn(false);
        when(eventStore.loadEvents("acc-1"))
                .thenReturn(List.of(
                        openedEvent,
                        new HoldPlacedEvent(
                                "acc-1",
                                "member-1",
                                "hold-1",
                                HoldType.COLLATERAL,
                                MoneyCents.of(1000),
                                NOW.plusSeconds(3600),
                                "REASON",
                                "idem-hold",
                                NOW)));
        when(replay.rebuild(anyList())).thenReturn(activeAccount);
        when(holdRepository.findById("hold-1")).thenReturn(Optional.of(hold));

        ReleaseHoldUseCase.ReleaseHoldResult result = useCase.execute(command);

        assertThat(result.status()).isEqualTo("RELEASED");
        verify(holdRepository).save(any());
        verify(eventStore).append(any(List.class));
        verify(projection).saveProjection(any());
        verify(idempotencyStore).save(anyString(), any(IdempotencyRecord.class));
        verify(outbox).publish(any(List.class));
    }

    @Test
    void throwsOnDoubleRelease() {
        ReleaseHoldUseCase.ReleaseHoldCommand command =
                new ReleaseHoldUseCase.ReleaseHoldCommand("idem-1", "acc-1", "member-1", "hold-1", NOW);

        AccountOpenedEvent openedEvent =
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE);
        Hold releasedHold = new Hold("hold-1", "acc-1", HoldType.COLLATERAL, MoneyCents.of(1000), NOW.plusSeconds(3600))
                .markAsReleased();
        com.solidaria.savings.domain.SavingsAccount activeAccount = new com.solidaria.savings.domain.SavingsAccount();
        activeAccount.apply(openedEvent);

        when(idempotencyStore.exists("idem-1")).thenReturn(false);
        when(eventStore.loadEvents("acc-1")).thenReturn(List.of(openedEvent));
        when(replay.rebuild(anyList())).thenReturn(activeAccount);
        when(holdRepository.findById("hold-1")).thenReturn(Optional.of(releasedHold));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(HoldAlreadyReleasedException.class);
    }
}
