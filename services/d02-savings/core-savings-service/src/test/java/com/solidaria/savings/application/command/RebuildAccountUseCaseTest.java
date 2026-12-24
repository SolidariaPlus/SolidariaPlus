package com.solidaria.savings.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RebuildAccountUseCaseTest {

    private AccountEventStorePort eventStore;
    private AccountProjectionPort projection;
    private EventReplayRebuilder replay;
    private RebuildAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        eventStore = mock(AccountEventStorePort.class);
        projection = mock(AccountProjectionPort.class);
        replay = mock(EventReplayRebuilder.class);
        useCase = new RebuildAccountUseCase(eventStore, projection, replay);
    }

    @Test
    void returnsNotFoundWhenNoEvents() {
        RebuildAccountUseCase.RebuildAccountCommand command = new RebuildAccountUseCase.RebuildAccountCommand("acc-1");

        when(eventStore.loadEvents("acc-1")).thenReturn(List.of());

        RebuildAccountUseCase.RebuildAccountResult result = useCase.execute(command);

        assertThat(result.accountId()).isEqualTo("acc-1");
        assertThat(result.rebuilt()).isFalse();
        assertThat(result.status()).isEqualTo("NOT_FOUND");
    }
}
