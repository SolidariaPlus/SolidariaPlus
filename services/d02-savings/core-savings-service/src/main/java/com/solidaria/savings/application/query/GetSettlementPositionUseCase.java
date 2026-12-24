package com.solidaria.savings.application.query;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.domain.BusinessDate;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settlement position of an account for the withdrawal of a member (RF-03-10, MS-01). Without a date, or with one that
 * is not in the past, it is the live position; an earlier time of the day still open is replayed from the events; a
 * closed day is its closing snapshot, or the balance rebuilt from the ledger when the snapshot was never taken
 * (nothing is held then).
 */
@Service
public class GetSettlementPositionUseCase {

    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final ClosingSnapshotPort snapshots;
    private final StatementQueryPort statementQuery;
    private final AccountEventStorePort eventStore;
    private final EventReplayRebuilder replay;

    public GetSettlementPositionUseCase(
            AccountProjectionPort projection,
            ClosingSnapshotPort snapshots,
            StatementQueryPort statementQuery,
            AccountEventStorePort eventStore,
            EventReplayRebuilder replay) {
        this.projection = projection;
        this.snapshots = snapshots;
        this.statementQuery = statementQuery;
        this.eventStore = eventStore;
        this.replay = replay;
    }

    public record GetSettlementPositionQuery(String accountId, Instant asOf) {}

    public record SettlementPositionDto(
            String accountId,
            MoneyAmount availableBalance,
            MoneyAmount heldBalance,
            MoneyAmount totalBalance,
            Instant asOf) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    @Transactional(readOnly = true)
    public SettlementPositionDto execute(GetSettlementPositionQuery query) {
        AccountProjectionView account = projection
                .findByAccountId(query.accountId())
                .orElseThrow(() -> new SavingsApplicationException(
                        Kind.ACCOUNT_NOT_FOUND, "Account not found: " + query.accountId()));
        Instant now = Instant.now();
        Instant asOf = query.asOf() == null ? now : query.asOf();
        if (!asOf.isBefore(now)) {
            return position(account.accountId(), account.balanceCents(), account.heldCents(), asOf);
        }
        // The open day has no closing snapshot yet: the one of the day before would hide today's movements and holds
        if (!BusinessDate.fromUtcInstant(asOf)
                .date()
                .isBefore(BusinessDate.fromUtcInstant(now).date())) {
            return openDayPosition(query.accountId(), asOf);
        }
        return snapshots
                .findLatestOnOrBefore(
                        query.accountId(), BusinessDate.fromUtcInstant(asOf).date())
                .map(snapshot -> position(account.accountId(), snapshot.balanceCents(), snapshot.heldCents(), asOf))
                .orElseGet(() ->
                        position(account.accountId(), statementQuery.balanceBefore(query.accountId(), asOf), 0, asOf));
    }

    private SettlementPositionDto openDayPosition(String accountId, Instant asOf) {
        var events = eventStore.loadEvents(accountId).stream()
                .filter(event -> !event.occurredAt().isAfter(asOf))
                .toList();
        if (events.isEmpty()) {
            return position(accountId, 0, 0, asOf);
        }
        SavingsAccount account = replay.rebuild(events);
        return position(
                accountId,
                account.getBalanceCents().cents(),
                account.getHeldCents().cents(),
                asOf);
    }

    private static SettlementPositionDto position(String accountId, long balance, long held, Instant asOf) {
        return new SettlementPositionDto(
                accountId,
                new MoneyAmount(balance - held, CURRENCY),
                new MoneyAmount(held, CURRENCY),
                new MoneyAmount(balance, CURRENCY),
                asOf);
    }
}
