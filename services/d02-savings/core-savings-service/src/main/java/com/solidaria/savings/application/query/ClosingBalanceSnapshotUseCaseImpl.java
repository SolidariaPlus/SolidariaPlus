package com.solidaria.savings.application.query;

import com.solidaria.savings.application.port.in.ClosingBalanceSnapshotUseCase;
import com.solidaria.savings.domain.ClosingBalanceSnapshot;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Closing balances of a date range for MS-04, read page by page until the range is complete (RF-03-09). */
@Service
public class ClosingBalanceSnapshotUseCaseImpl implements ClosingBalanceSnapshotUseCase {

    /** About ten years of days; the range of a request is not expected to be larger. */
    private static final int MAX_SNAPSHOTS = 3_700;

    private final GetClosingBalanceSnapshotsUseCase snapshots;

    public ClosingBalanceSnapshotUseCaseImpl(GetClosingBalanceSnapshotsUseCase snapshots) {
        this.snapshots = snapshots;
    }

    @Override
    public List<ClosingBalanceSnapshot> getClosingBalanceSnapshots(String accountId, Instant from, Instant to) {
        List<ClosingBalanceSnapshot> all = new ArrayList<>();
        LocalDate cursor = null;
        do {
            GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsResult page =
                    snapshots.execute(new GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsQuery(
                            accountId, from, to, cursor, GetClosingBalanceSnapshotsUseCase.MAX_PAGE_SIZE));
            page.snapshots()
                    .forEach(snapshot -> all.add(new ClosingBalanceSnapshot(
                            accountId,
                            BigInteger.valueOf(snapshot.closingBalance().minorUnits()),
                            snapshot.closingBalance().currencyCode(),
                            snapshot.closedAt())));
            cursor = page.nextCursor();
        } while (cursor != null && all.size() < MAX_SNAPSHOTS);
        return all;
    }
}
