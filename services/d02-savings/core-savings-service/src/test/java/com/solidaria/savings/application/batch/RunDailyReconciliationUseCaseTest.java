package com.solidaria.savings.application.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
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
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RunDailyReconciliationUseCaseTest {

    private AccountProjectionPort projection;
    private StatementQueryPort statementQuery;
    private ReconciliationAlertPort alert;
    private TotalDepositsControlPort totalDeposits;
    private RunDailyReconciliationUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        statementQuery = mock(StatementQueryPort.class);
        alert = mock(ReconciliationAlertPort.class);
        totalDeposits = mock(TotalDepositsControlPort.class);
        useCase = new RunDailyReconciliationUseCase(projection, statementQuery, alert, totalDeposits);
    }

    private static AccountProjectionView account(String id, long balance) {
        Instant now = Instant.now();
        return new AccountProjectionView(id, "m-" + id, balance, 0, balance, "ACTIVE", 1, now, now);
    }

    @Test
    void isBalancedWhenEveryProjectionMatchesItsLedger() {
        when(projection.findPage(any(), anyInt())).thenReturn(List.of(account("a", 100), account("b", 200)));
        when(statementQuery.balanceBefore(eq("a"), any())).thenReturn(100L);
        when(statementQuery.balanceBefore(eq("b"), any())).thenReturn(200L);

        var result = useCase.execute();

        assertThat(result.balanced()).isTrue();
        assertThat(result.mismatchedAccounts()).isEmpty();
        verify(alert, never()).criticalMismatch(anyList());
    }

    @Test
    void isBalancedWithoutAccounts() {
        when(projection.findPage(any(), anyInt())).thenReturn(List.of());

        assertThat(useCase.execute().balanced()).isTrue();
        verify(alert, never()).criticalMismatch(anyList());
    }

    @Test
    void namesTheAccountWhoseBalanceDiffersFromItsLedgerAndRaisesTheAlert() {
        when(projection.findPage(any(), anyInt())).thenReturn(List.of(account("a", 100), account("b", 200)));
        when(statementQuery.balanceBefore(eq("a"), any())).thenReturn(100L);
        when(statementQuery.balanceBefore(eq("b"), any())).thenReturn(150L);

        var result = useCase.execute();

        assertThat(result.balanced()).isFalse();
        assertThat(result.mismatchedAccounts()).containsExactly("b");
        verify(alert).criticalMismatch(List.of("b"));
    }

    @Test
    void raisesTheAlertWhenTheBalancesDoNotAddUpToTheTotalDepositsControl() {
        when(projection.findPage(any(), anyInt())).thenReturn(List.of(account("a", 100)));
        when(statementQuery.balanceBefore(eq("a"), any())).thenReturn(100L);
        when(projection.sumBalanceCents()).thenReturn(100L);
        when(totalDeposits.totalCents()).thenReturn(90L);

        var result = useCase.execute();

        assertThat(result.balanced()).isFalse();
        assertThat(result.totalDepositsMatch()).isFalse();
        assertThat(result.mismatchedAccounts()).isEmpty();
        verify(alert).criticalTotalMismatch(100L, 90L);
    }
}
