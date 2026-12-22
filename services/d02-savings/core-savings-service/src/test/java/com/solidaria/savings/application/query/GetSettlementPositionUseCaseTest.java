package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GetSettlementPositionUseCaseTest {

    private AccountProjectionPort projection;
    private ClosingSnapshotPort snapshots;
    private StatementQueryPort statementQuery;
    private AccountEventStorePort eventStore;
    private GetSettlementPositionUseCase useCase;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        snapshots = mock(ClosingSnapshotPort.class);
        statementQuery = mock(StatementQueryPort.class);
        eventStore = mock(AccountEventStorePort.class);
        useCase = new GetSettlementPositionUseCase(
                projection, snapshots, statementQuery, eventStore, new EventReplayRebuilder());
        Instant now = Instant.now();
        when(projection.findByAccountId("acc-1"))
                .thenReturn(Optional.of(
                        new AccountProjectionView("acc-1", "m-1", 10_000, 2_500, 7_500, "ACTIVE", 3, now, now)));
    }

    @Test
    void withoutADateItIsTheLivePosition() {
        var result = useCase.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery("acc-1", null));

        assertThat(result.totalBalance().minorUnits()).isEqualTo(10_000);
        assertThat(result.heldBalance().minorUnits()).isEqualTo(2_500);
        assertThat(result.availableBalance().minorUnits()).isEqualTo(7_500);
    }

    @Test
    void aPastDateUsesTheClosingSnapshot() {
        Instant past = Instant.now().minusSeconds(3 * 86_400);
        when(snapshots.findLatestOnOrBefore(any(), any()))
                .thenReturn(Optional.of(
                        new ClosingSnapshotView("acc-1", LocalDate.now().minusDays(3), 4_000, 1_000, "USD", past)));

        var result = useCase.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery("acc-1", past));

        assertThat(result.totalBalance().minorUnits()).isEqualTo(4_000);
        assertThat(result.availableBalance().minorUnits()).isEqualTo(3_000);
        assertThat(result.asOf()).isEqualTo(past);
    }

    @Test
    void aPastDateWithoutSnapshotIsRebuiltFromTheLedger() {
        Instant past = Instant.now().minusSeconds(3 * 86_400);
        when(snapshots.findLatestOnOrBefore(any(), any())).thenReturn(Optional.empty());
        when(statementQuery.balanceBefore("acc-1", past)).thenReturn(1_200L);

        var result = useCase.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery("acc-1", past));

        assertThat(result.totalBalance().minorUnits()).isEqualTo(1_200);
        assertThat(result.heldBalance().minorUnits()).isZero();
    }

    @Test
    void anEarlierTimeOfTheOpenDayIsReplayedFromTheEventsWithoutTheSnapshotOfYesterday() {
        Instant asOf = Instant.now().minusMillis(5);
        when(eventStore.loadEvents("acc-1"))
                .thenReturn(List.of(
                        new AccountOpenedEvent("acc-1", "m-1", MoneyCents.of(0), "USD", asOf.minusSeconds(2), null),
                        new AccountCreditedEvent(
                                "acc-1", "m-1", MoneyCents.of(900), "USD", "DEPOSIT", "k-1", asOf.minusSeconds(1)),
                        new AccountCreditedEvent(
                                "acc-1", "m-1", MoneyCents.of(100), "USD", "DEPOSIT", "k-2", asOf.plusSeconds(60))));

        var result = useCase.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery("acc-1", asOf));

        assertThat(result.totalBalance().minorUnits()).isEqualTo(900);
    }

    @Test
    void anUnknownAccountIsNotFound() {
        when(projection.findByAccountId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                        useCase.execute(new GetSettlementPositionUseCase.GetSettlementPositionQuery("missing", null)))
                .isInstanceOf(SavingsApplicationException.class);
    }
}
