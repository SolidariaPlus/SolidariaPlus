package com.solidaria.savings.application.query;

import com.solidaria.savings.application.MemberClosingSnapshotView;
import com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Closing balances of every account for a past business date, for the interest accrual of MS-04. A day whose snapshots
 * are missing (the service was stopped at midnight) is generated from the ledger before the first page is served.
 */
@Service
public class ListClosingBalancesUseCase {

    static final int MAX_PAGE_SIZE = 500;
    static final int DEFAULT_PAGE_SIZE = 100;

    private final ClosingSnapshotPort snapshotPort;
    private final GenerateClosingBalanceSnapshotUseCase generate;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public ListClosingBalancesUseCase(
            ClosingSnapshotPort snapshotPort, GenerateClosingBalanceSnapshotUseCase generate) {
        this(snapshotPort, generate, Clock.systemUTC());
    }

    ListClosingBalancesUseCase(
            ClosingSnapshotPort snapshotPort, GenerateClosingBalanceSnapshotUseCase generate, Clock clock) {
        this.snapshotPort = snapshotPort;
        this.generate = generate;
        this.clock = clock;
    }

    /** {@code nextAccountId} is null on the last page. */
    public record Page(List<MemberClosingSnapshotView> balances, String nextAccountId) {}

    public Page execute(LocalDate date, String afterAccountId, int size) {
        LocalDate today = BusinessDate.fromUtcInstant(Instant.now(clock)).date();
        if (!date.isBefore(today)) {
            throw new SavingsApplicationException(
                    SavingsApplicationException.Kind.VALIDATION_FAILED, "The business date has not closed yet");
        }
        int limit = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        BusinessDate businessDate = new BusinessDate(date);
        if (afterAccountId == null && snapshotPort.hasMissing(date, businessDate.endOfDayCutoff())) {
            generate.execute(new GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotCommand(businessDate));
        }
        List<MemberClosingSnapshotView> found = snapshotPort.findByDate(date, afterAccountId, limit + 1);
        if (found.size() <= limit) {
            return new Page(found, null);
        }
        List<MemberClosingSnapshotView> page = found.subList(0, limit);
        return new Page(page, page.get(limit - 1).snapshot().accountId());
    }
}
