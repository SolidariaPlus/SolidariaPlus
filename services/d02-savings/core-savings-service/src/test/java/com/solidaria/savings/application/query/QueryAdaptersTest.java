package com.solidaria.savings.application.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.exception.HoldNotFoundException;
import com.solidaria.savings.domain.exception.InsufficientAvailableBalanceException;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.support.ApplicationFixtures;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QueryAdaptersTest {

    private static final String ACCOUNT = ApplicationFixtures.ACCOUNT;
    private static final Instant NOW = ApplicationFixtures.NOW;

    private AccountProjectionPort projection;
    private AccountEventStorePort eventStore;
    private ClosingSnapshotPort snapshots;
    private StatementQueryPort statementQuery;

    @BeforeEach
    void setUp() {
        projection = mock(AccountProjectionPort.class);
        eventStore = mock(AccountEventStorePort.class);
        snapshots = mock(ClosingSnapshotPort.class);
        statementQuery = mock(StatementQueryPort.class);
        when(projection.findByAccountId(ACCOUNT))
                .thenReturn(Optional.of(
                        new AccountProjectionView(ACCOUNT, "mem", 9_000, 2_000, 7_000, "ACTIVE", 4, NOW, NOW)));
    }

    private AccountQueryUseCaseImpl accountQueries() {
        return new AccountQueryUseCaseImpl(
                projection,
                eventStore,
                new EventReplayRebuilder(),
                new GetSettlementPositionUseCase(projection, snapshots, statementQuery));
    }

    @Test
    void theAccountComesFromTheProjection() {
        var account = accountQueries().getAccount(ACCOUNT);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getAvailableBalanceMinorUnits().longValue()).isEqualTo(7_000);
        assertThat(account.getHeldBalanceMinorUnits().longValue()).isEqualTo(2_000);
    }

    @Test
    void activeHoldsAreReplayedFromTheLedger() {
        when(eventStore.loadEvents(ACCOUNT)).thenReturn(ApplicationFixtures.history(5_000));

        assertThat(accountQueries().getActiveHolds(ACCOUNT)).isEmpty();
    }

    @Test
    void anUnknownAccountHasNoHoldsToShow() {
        when(projection.findByAccountId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountQueries().getActiveHolds("missing"))
                .isInstanceOf(SavingsApplicationException.class);
    }

    @Test
    void theLivePositionAndClosingBalanceUseTheProjection() {
        var position = accountQueries().getSettlementPosition(ACCOUNT, null);

        assertThat(position.availableBalanceMinorUnits().longValue()).isEqualTo(7_000);
        assertThat(position.heldBalanceMinorUnits().longValue()).isEqualTo(2_000);
        assertThat(accountQueries().getClosingBalance(ACCOUNT, null)).isEqualByComparingTo(new BigDecimal("90.00"));
    }

    @Test
    void closingSnapshotsAreReadPageByPageUntilTheRangeIsComplete() {
        var first = new ClosingSnapshotView(ACCOUNT, LocalDate.of(2026, 12, 1), 100, 0, "USD", NOW);
        var second = new ClosingSnapshotView(ACCOUNT, LocalDate.of(2026, 12, 2), 200, 0, "USD", NOW);
        when(snapshots.find(eq(ACCOUNT), any(), any(), eq(null), anyInt())).thenReturn(List.of(first, second));
        var useCase = new ClosingBalanceSnapshotUseCaseImpl(new GetClosingBalanceSnapshotsUseCase(snapshots));

        var all = useCase.getClosingBalanceSnapshots(ACCOUNT, NOW.minusSeconds(86_400 * 3), NOW);

        assertThat(all).hasSize(2);
        assertThat(all.get(1).balanceMinorUnits().longValue()).isEqualTo(200);
    }

    @Test
    void aSnapshotPageReportsTheCursorOnlyWhenMoreRemain() {
        var useCase = new GetClosingBalanceSnapshotsUseCase(snapshots);
        var a = new ClosingSnapshotView(ACCOUNT, LocalDate.of(2026, 12, 1), 100, 0, "USD", NOW);
        var b = new ClosingSnapshotView(ACCOUNT, LocalDate.of(2026, 12, 2), 200, 0, "USD", NOW);
        when(snapshots.find(eq(ACCOUNT), any(), any(), eq(null), eq(2))).thenReturn(List.of(a, b));

        var page = useCase.execute(new GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsQuery(
                ACCOUNT, NOW.minusSeconds(86_400 * 3), NOW, null, 1));

        assertThat(page.snapshots()).hasSize(1);
        assertThat(page.nextCursor()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void theSavingsAccountCarriesTheStatutoryDisclosures() {
        var dto = new GetSavingsAccountUseCase(projection)
                .execute(new GetSavingsAccountUseCase.GetSavingsAccountQuery(ACCOUNT));

        assertThat(dto.memberId()).isEqualTo("mem");
        assertThat(dto.n09Disclosure().required()).isTrue();
        assertThat(dto.rn0215Disclosure().code()).isEqualTo("RN-02-15");
    }

    @Test
    void aMissingSavingsAccountIsNotFound() {
        when(projection.findByAccountId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new GetSavingsAccountUseCase(projection)
                        .execute(new GetSavingsAccountUseCase.GetSavingsAccountQuery("missing")))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.ACCOUNT_NOT_FOUND));
    }

    @Test
    void aStoredResponseSurvivesTheRoundTripWithQuotesAndBackslashes() {
        var original = new StoredResponse("mv", ACCOUNT, "CREDITED", "say \"hi\" \\ bye", 1_250);

        var read = StoredResponse.fromJson(original.toJson()).orElseThrow();

        assertThat(read).isEqualTo(original);
    }

    @Test
    void unreadableStoredResponsesAreIgnored() {
        assertThat(StoredResponse.fromJson(null)).isEmpty();
        assertThat(StoredResponse.fromJson("  ")).isEmpty();
        assertThat(StoredResponse.fromJson("{\"other\":1}")).isEmpty();
        assertThat(StoredResponse.fromJson("{\"movementId\":\"m\"}")
                        .orElseThrow()
                        .amountCents())
                .isZero();
    }

    @Test
    void domainFailuresAreTranslatedToApplicationKinds() {
        assertThatThrownBy(() -> CommandSupport.domain(() -> {
                    throw new HoldNotFoundException("h");
                }))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.HOLD_NOT_FOUND));
        assertThatThrownBy(() -> CommandSupport.domain(() -> {
                    throw new InsufficientAvailableBalanceException(MoneyCents.of(1), MoneyCents.of(0));
                }))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.INSUFFICIENT_FUNDS));
        assertThatThrownBy(() -> CommandSupport.domain(() -> {
                    throw new IllegalArgumentException("bad");
                }))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.VALIDATION_FAILED));
        assertThat(CommandSupport.domain(() -> 7)).isEqualTo(7);
    }

    @Test
    void anAccountWithoutEventsDoesNotExist() {
        when(eventStore.loadEvents("none")).thenReturn(List.of());

        assertThatThrownBy(() -> CommandSupport.load(eventStore, new EventReplayRebuilder(), "none"))
                .isInstanceOfSatisfying(
                        SavingsApplicationException.class,
                        e -> assertThat(e.kind()).isEqualTo(Kind.ACCOUNT_NOT_FOUND));
    }

    @Test
    void aReplayWithAnUnreadableRecordFallsBackToAGenericReplayedAnswer() {
        var store = new ApplicationFixtures.InMemoryIdempotencyStore();
        store.save("k", new IdempotencyRecord("k", "m", "T", "not json", NOW));

        var replay = CommandSupport.replay(store, "k", ACCOUNT, 50, NOW).orElseThrow();

        assertThat(replay.status()).isEqualTo("REPLAYED");
        assertThat(CommandSupport.replay(store, "other", ACCOUNT, 50, NOW)).isEmpty();
    }
}
