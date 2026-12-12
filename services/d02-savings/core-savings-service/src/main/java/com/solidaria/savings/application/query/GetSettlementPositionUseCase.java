package com.solidaria.savings.application.query;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settlement position of an account for the withdrawal of a member (RF-03-10, MS-01). Without a date, or with one that
 * is not in the past, it is the live position; with a past date it is the closing snapshot of that day, or the balance
 * rebuilt from the ledger when the snapshot was never taken (nothing is held then).
 */
@Service
public class GetSettlementPositionUseCase {

    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final ClosingSnapshotPort snapshots;
    private final StatementQueryPort statementQuery;

    public GetSettlementPositionUseCase(
            AccountProjectionPort projection, ClosingSnapshotPort snapshots, StatementQueryPort statementQuery) {
        this.projection = projection;
        this.snapshots = snapshots;
        this.statementQuery = statementQuery;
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
        return snapshots
                .findLatestOnOrBefore(
                        query.accountId(), BusinessDate.fromUtcInstant(asOf).date())
                .map(snapshot -> position(account.accountId(), snapshot.balanceCents(), snapshot.heldCents(), asOf))
                .orElseGet(() ->
                        position(account.accountId(), statementQuery.balanceBefore(query.accountId(), asOf), 0, asOf));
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
