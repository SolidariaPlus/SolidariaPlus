package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OpenSavingsAccountUseCaseTest {

    private IdempotencyStorePort idempotencyStore;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private EventReplayRebuilder replay;
    private OpenSavingsAccountUseCase useCase;

    private static final Instant NOW = Instant.now();

    @BeforeEach
    void setUp() {
        idempotencyStore = mock(IdempotencyStorePort.class);
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        replay = mock(EventReplayRebuilder.class);
        useCase = new OpenSavingsAccountUseCase(idempotencyStore, eventStore, projection, outbox, replay);
    }

    @Test
    void opensAccountSuccessfully() {
        OpenSavingsAccountUseCase.OpenAccountCommand command =
                new OpenSavingsAccountUseCase.OpenAccountCommand("idem-1", "acc-1", "member-1", "USD", NOW);

        when(idempotencyStore.exists("idem-1")).thenReturn(false);
        when(eventStore.loadEvents("acc-1")).thenReturn(List.of());

        OpenSavingsAccountUseCase.OpenAccountResult result = useCase.execute(command);

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.status()).isEqualTo("ACTIVE");
        verify(eventStore).append(any(List.class));
        verify(projection).saveProjection(any());
        verify(idempotencyStore).save(anyString(), any(IdempotencyRecord.class));
        verify(outbox).publish(any(List.class));
    }

    @Test
    void returnsDuplicateOnIdempotentKey() {
        OpenSavingsAccountUseCase.OpenAccountCommand command =
                new OpenSavingsAccountUseCase.OpenAccountCommand("idem-1", "acc-1", "member-1", "USD", NOW);

        when(idempotencyStore.exists("idem-1")).thenReturn(true);
        when(idempotencyStore.get("idem-1"))
                .thenReturn(Optional.of(new IdempotencyRecord(
                        "idem-1", "member-1", "AccountOpened", "{}", NOW, NOW.plusSeconds(3600))));

        OpenSavingsAccountUseCase.OpenAccountResult result = useCase.execute(command);

        assertThat(result.status()).isEqualTo("DUPLICATE");
        verify(eventStore, never()).append(any(List.class));
    }
}
