package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.MemberClosingSnapshotView;
import com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListClosingBalancesUseCaseTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);
    private final ClosingSnapshotPort snapshots = mock(ClosingSnapshotPort.class);
    private final GenerateClosingBalanceSnapshotUseCase generate = mock(GenerateClosingBalanceSnapshotUseCase.class);
    // 04:00 UTC of the 12th is still the 11th in Guayaquil
    private final ListClosingBalancesUseCase useCase = new ListClosingBalancesUseCase(
            snapshots, generate, Clock.fixed(Instant.parse("2026-12-12T04:00:00Z"), ZoneOffset.UTC));

    @Test
    void rejectsADayThatHasNotClosed() {
        assertThatThrownBy(() -> useCase.execute(LocalDate.of(2026, 12, 11), null, 10))
                .isInstanceOf(SavingsApplicationException.class);
    }

    @Test
    void generatesTheMissingSnapshotsOnlyBeforeTheFirstPage() {
        when(snapshots.hasMissing(any(), any())).thenReturn(true);

        useCase.execute(DAY, null, 10);
        verify(generate).execute(any());

        var other = mock(GenerateClosingBalanceSnapshotUseCase.class);
        new ListClosingBalancesUseCase(snapshots, other).execute(DAY.minusYears(1), "some-account", 10);
        verify(other, never()).execute(any());
    }

    @Test
    void returnsACursorWhileThereAreMorePages() {
        when(snapshots.findByDate(DAY, null, 2)).thenReturn(List.of(balance("a"), balance("b")));

        ListClosingBalancesUseCase.Page page = useCase.execute(DAY, null, 1);

        assertThat(page.balances()).hasSize(1);
        assertThat(page.nextAccountId()).isEqualTo("a");
    }

    private static MemberClosingSnapshotView balance(String accountId) {
        return new MemberClosingSnapshotView(
                "member", new ClosingSnapshotView(accountId, DAY, 100, 0, "USD", Instant.EPOCH));
    }
}
