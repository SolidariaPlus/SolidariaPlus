package com.solidaria.savings.application.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ReconciliationAlertPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RunDailyReconciliationUseCaseTest {

    private AccountProjectionPort projection;
    private TotalDepositsControlPort totalDeposits;
    private StatementQueryPort statementQuery;
    private ReconciliationAlertPort alert;
    private RunDailyReconciliationUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        statementQuery = mock(StatementQueryPort.class);
        alert = mock(ReconciliationAlertPort.class);
        useCase = new RunDailyReconciliationUseCase(projection, totalDeposits, statementQuery, alert);
    }

    private static AccountProjectionView account(String id, long balance) {
        Instant now = Instant.now();
        return new AccountProjectionView(id, "m-" + id, balance, 0, balance, "ACTIVE", 1, now, now);
    }

    @Test
    void isBalancedWhenControlTotalLedgerAndProjectionsAgree() {
        when(totalDeposits.currentTotal()).thenReturn(MoneyCents.of(300));
        when(projection.sumBalanceCents()).thenReturn(300L);
        when(projection.findPage(any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(account("a", 100), account("b", 200)));
        when(statementQuery.balanceBefore(eq("a"), any())).thenReturn(100L);
        when(statementQuery.balanceBefore(eq("b"), any())).thenReturn(200L);

        var result = useCase.execute();

        assertThat(result.balanced()).isTrue();
        assertThat(result.mismatchedAccounts()).isEmpty();
        verify(alert, never()).criticalMismatch(anyLong(), anyLong(), anyList());
    }

    @Test
    void raisesACriticalAlertWhenTheControlTotalDiffers() {
        when(totalDeposits.currentTotal()).thenReturn(MoneyCents.of(350));
        when(projection.sumBalanceCents()).thenReturn(300L);
        when(projection.findPage(any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());

        var result = useCase.execute();

        assertThat(result.balanced()).isFalse();
        assertThat(result.expectedTotal().minorUnits()).isEqualTo(350);
        assertThat(result.actualTotal().minorUnits()).isEqualTo(300);
        verify(alert).criticalMismatch(350, 300, List.of());
    }

    @Test
    void namesTheAccountWhoseBalanceDiffersFromItsLedger() {
        when(totalDeposits.currentTotal()).thenReturn(MoneyCents.of(300));
        when(projection.sumBalanceCents()).thenReturn(300L);
        when(projection.findPage(any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(account("a", 100), account("b", 200)));
        when(statementQuery.balanceBefore(eq("a"), any())).thenReturn(100L);
        when(statementQuery.balanceBefore(eq("b"), any())).thenReturn(150L);

        var result = useCase.execute();

        assertThat(result.balanced()).isFalse();
        assertThat(result.mismatchedAccounts()).containsExactly("b");
        verify(alert).criticalMismatch(300, 300, List.of("b"));
    }
}
