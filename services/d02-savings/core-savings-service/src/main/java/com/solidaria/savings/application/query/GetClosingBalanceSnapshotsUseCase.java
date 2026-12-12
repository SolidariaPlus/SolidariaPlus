package com.solidaria.savings.application.query;

import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serves the daily closing balances (23:59:59.999 America/Guayaquil) to MS-04, page by page (RF-03-09). The cursor is
 * the last business date of the previous page.
 */
@Service
public class GetClosingBalanceSnapshotsUseCase {

    static final int MAX_PAGE_SIZE = 500;
    static final int DEFAULT_PAGE_SIZE = 100;

    private final ClosingSnapshotPort snapshotPort;

    public GetClosingBalanceSnapshotsUseCase(ClosingSnapshotPort snapshotPort) {
        this.snapshotPort = snapshotPort;
    }

    /** {@code cursor} is the last date already received, or null; {@code size} is capped at 500. */
    public record GetClosingBalanceSnapshotsQuery(
            String accountId, Instant from, Instant to, LocalDate cursor, int size) {

        public GetClosingBalanceSnapshotsQuery(String accountId, Instant from, Instant to) {
            this(accountId, from, to, null, DEFAULT_PAGE_SIZE);
        }
    }

    /** {@code nextCursor} is null on the last page. */
    public record GetClosingBalanceSnapshotsResult(
            String accountId, List<SnapshotDto> snapshots, LocalDate nextCursor) {}

    public record SnapshotDto(
            BusinessDate businessDate, MoneyAmount closingBalance, MoneyAmount heldBalance, Instant closedAt) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    @Transactional(readOnly = true)
    public GetClosingBalanceSnapshotsResult execute(GetClosingBalanceSnapshotsQuery query) {
        int size = query.size() <= 0 ? DEFAULT_PAGE_SIZE : Math.min(query.size(), MAX_PAGE_SIZE);
        LocalDate from = BusinessDate.fromUtcInstant(query.from()).date();
        LocalDate to = BusinessDate.fromUtcInstant(query.to()).date();

        // One more than the page tells whether another page exists
        List<ClosingSnapshotView> found = snapshotPort.find(query.accountId(), from, to, query.cursor(), size + 1);
        boolean hasMore = found.size() > size;
        List<ClosingSnapshotView> page = hasMore ? found.subList(0, size) : found;

        List<SnapshotDto> snapshots = page.stream()
                .map(view -> new SnapshotDto(
                        new BusinessDate(view.businessDate()),
                        new MoneyAmount(view.balanceCents(), view.currencyCode()),
                        new MoneyAmount(view.heldCents(), view.currencyCode()),
                        view.closedAt()))
                .toList();
        LocalDate next = hasMore ? page.get(page.size() - 1).businessDate() : null;
        return new GetClosingBalanceSnapshotsResult(query.accountId(), snapshots, next);
    }
}
