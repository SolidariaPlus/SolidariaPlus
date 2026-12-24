package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountOpenedDto;
import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.ProcessedEventPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OpenSavingsAccountUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-11T15:00:00Z");
    private static final String MEMBER = "22222222-2222-2222-2222-222222222222";

    private ProcessedEventPort processedEvents;
    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private OutboxPort outbox;
    private OpenSavingsAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        processedEvents = mock(ProcessedEventPort.class);
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        outbox = mock(OutboxPort.class);
        useCase = new OpenSavingsAccountUseCase(processedEvents, eventStore, projection, outbox);
        when(processedEvents.markProcessed("evt-1:" + MEMBER)).thenReturn(true);
        when(projection.findByMemberId(MEMBER)).thenReturn(Optional.empty());
    }

    private static OpenSavingsAccountUseCase.OpenAccountCommand command() {
        return new OpenSavingsAccountUseCase.OpenAccountCommand("evt-1", MEMBER, "USD", NOW);
    }

    @Test
    void opensAZeroBalanceAccountAndStagesAccountOpenedAndAudit() {
        var result = useCase.execute(command());

        assertThat(result.status()).isEqualTo("ACTIVE");
        assertThat(result.accountId()).isEqualTo(OpenSavingsAccountUseCase.accountIdOf(MEMBER));
        verify(eventStore).append(any(List.class));
        verify(projection).saveProjection(any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OutboxEvent>> staged = ArgumentCaptor.forClass(List.class);
        verify(outbox).publish(staged.capture());
        assertThat(staged.getValue()).hasSize(2);
        assertThat(staged.getValue().get(0)).isInstanceOf(AccountOpenedDto.class);
    }

    @Test
    void aRedeliveredEventChangesNothing() {
        when(processedEvents.markProcessed("evt-1:" + MEMBER)).thenReturn(false);

        var result = useCase.execute(command());

        assertThat(result.status()).isEqualTo("DUPLICATE");
        verify(eventStore, never()).append(any(List.class));
        verify(outbox, never()).publish(any(List.class));
    }

    @Test
    void aMemberWithAnAccountDoesNotGetASecondOne() {
        when(projection.findByMemberId(MEMBER))
                .thenReturn(Optional.of(new AccountProjectionView("acc", MEMBER, 0, 0, 0, "ACTIVE", 1, NOW, NOW)));

        var result = useCase.execute(command());

        assertThat(result.message()).contains("already");
        verify(eventStore, never()).append(any(List.class));
    }

    @Test
    void theAccountIdOfAMemberIsStable() {
        assertThat(OpenSavingsAccountUseCase.accountIdOf(MEMBER))
                .isEqualTo(OpenSavingsAccountUseCase.accountIdOf(MEMBER))
                .isNotEqualTo(OpenSavingsAccountUseCase.accountIdOf("another"));
    }
}
