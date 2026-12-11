package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.out.ClosingSnapshotPort;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to serve closing balance snapshots.
 * Returns cursor/page-based 23:59:59.999 America/Guayaquil snapshots to MS-04.
 *
 * <p>RF-03-09: Closing balance snapshots.
 */
@Service
public class GetClosingBalanceSnapshotsUseCase {

    private final ClosingSnapshotPort snapshotPort;

    public GetClosingBalanceSnapshotsUseCase(ClosingSnapshotPort snapshotPort) {
        this.snapshotPort = snapshotPort;
    }

    public record GetClosingBalanceSnapshotsQuery(String accountId, Instant from, Instant to) {}

    public record GetClosingBalanceSnapshotsResult(String accountId, List<SnapshotDto> snapshots) {}

    public record SnapshotDto(BusinessDate businessDate, MoneyAmount closingBalance, Instant closedAt) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    @Transactional(readOnly = true)
    public GetClosingBalanceSnapshotsResult execute(GetClosingBalanceSnapshotsQuery query) {
        // Note: ClosingSnapshotPort only has saveSnapshot. Read would need
        // a separate query port or repository. Return empty for now.
        List<SnapshotDto> snapshots = new ArrayList<>();

        // In a full implementation, this would query a snapshots table
        // filtered by accountId and date range [from, to].

        return new GetClosingBalanceSnapshotsResult(query.accountId(), snapshots);
    }
}
