package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.HoldRepository;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlaceHoldUseCaseTest {

    private IdempotencyStorePort idempotencyStore;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private HoldRepository holdRepository;
    private EventReplayRebuilder replay;
    private PlaceHoldUseCase useCase;

    private static final Instant NOW = Instant.now();

    @BeforeEach
    void setUp() {
        idempotencyStore = mock(IdempotencyStorePort.class);
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        holdRepository = mock(HoldRepository.class);
        replay = mock(EventReplayRebuilder.class);
        useCase = new PlaceHoldUseCase(idempotencyStore, eventStore, projection, outbox, holdRepository, replay);
    }

    @Test
    void placesHoldSuccessfully() {
        PlaceHoldUseCase.PlaceHoldCommand command = new PlaceHoldUseCase.PlaceHoldCommand(
                "idem-1",
                "acc-1",
                "member-1",
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                NOW);

        AccountOpenedEvent openedEvent =
                new AccountOpenedEvent("acc-1", "member-1", MoneyCents.of(5000), "USD", NOW, AccountStatus.ACTIVE);
        com.solidaria.savings.domain.SavingsAccount activeAccount = new com.solidaria.savings.domain.SavingsAccount();
        activeAccount.apply(openedEvent);

        when(idempotencyStore.exists("idem-1")).thenReturn(false);
        when(eventStore.loadEvents("acc-1")).thenReturn(List.of(openedEvent));
        when(replay.rebuild(anyList())).thenReturn(activeAccount);

        PlaceHoldUseCase.PlaceHoldResult result = useCase.execute(command);

        assertThat(result.status()).isEqualTo("HELD");
        verify(holdRepository).save(any());
        verify(eventStore).append(any(List.class));
        verify(projection).saveProjection(any());
        verify(idempotencyStore).save(anyString(), any(IdempotencyRecord.class));
        verify(outbox).publish(any(List.class));
    }

    @Test
    void returnsDuplicateOnIdempotentKey() {
        PlaceHoldUseCase.PlaceHoldCommand command = new PlaceHoldUseCase.PlaceHoldCommand(
                "idem-1",
                "acc-1",
                "member-1",
                "hold-1",
                HoldType.COLLATERAL,
                MoneyCents.of(1000),
                NOW.plusSeconds(3600),
                "REASON",
                NOW);

        when(idempotencyStore.exists("idem-1")).thenReturn(true);
        when(idempotencyStore.get("idem-1"))
                .thenReturn(Optional.of(
                        new IdempotencyRecord("idem-1", "member-1", "HoldPlaced", "{}", NOW, NOW.plusSeconds(3600))));

        PlaceHoldUseCase.PlaceHoldResult result = useCase.execute(command);

        assertThat(result.status()).isEqualTo("DUPLICATE");
        verify(eventStore, never()).append(any(List.class));
    }
}
