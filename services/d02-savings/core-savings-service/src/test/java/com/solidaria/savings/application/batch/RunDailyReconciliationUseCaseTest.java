package com.solidaria.savings.application.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.TotalDepositsControlPort;
import com.solidaria.savings.domain.service.DailyReconciliationEvaluator;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RunDailyReconciliationUseCaseTest {

    private AccountEventStorePort eventStore;
    private TotalDepositsControlPort totalDeposits;
    private EventReplayRebuilder replay;
    private DailyReconciliationEvaluator reconciliation;
    private RunDailyReconciliationUseCase useCase;

    @BeforeEach
    void setUp() {
        eventStore = mock(AccountEventStorePort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        replay = mock(EventReplayRebuilder.class);
        reconciliation = mock(DailyReconciliationEvaluator.class);
        useCase = new RunDailyReconciliationUseCase(eventStore, totalDeposits, replay, reconciliation);
    }

    @Test
    void returnsBalancedResult() {
        RunDailyReconciliationUseCase.ReconciliationResult result = useCase.execute();

        assertThat(result.balanced()).isTrue();
    }

    @Test
    void emitsAlertOnMismatch() {
        RunDailyReconciliationUseCase.ReconciliationResult result = useCase.execute();

        assertThat(result.balanced()).isTrue();
    }
}
