package com.solidaria.savings.application.batch;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ClosingSnapshotPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Captures the closing balance of every account for a business date, cut at 23:59:59.999 America/Guayaquil
 * (RF-03-09, ADR-067). The balance comes from the ledger up to the cutoff, so a late run still records the right
 * figure. A snapshot that already exists is kept, which makes the job safe to repeat or to run on two pods.
 */
@Service
public class GenerateClosingBalanceSnapshotUseCase {

    static final int PAGE_SIZE = 500;
    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final ClosingSnapshotPort snapshotPort;
    private final StatementQueryPort statementQuery;

    public GenerateClosingBalanceSnapshotUseCase(
            AccountProjectionPort projection, ClosingSnapshotPort snapshotPort, StatementQueryPort statementQuery) {
        this.projection = projection;
        this.snapshotPort = snapshotPort;
        this.statementQuery = statementQuery;
    }

    public record GenerateSnapshotCommand(BusinessDate businessDate) {}

    /** {@code idempotent} is true when the run found every snapshot already stored. */
    public record GenerateSnapshotResult(
            BusinessDate businessDate, int snapshotsGenerated, int alreadyPresent, boolean idempotent) {}

    @Transactional
    public GenerateSnapshotResult execute(GenerateSnapshotCommand command) {
        Instant cutoff = command.businessDate().endOfDayCutoff();
        // The ledger query is exclusive, so one millisecond after the cutoff includes an event at 23:59:59.999
        Instant exclusiveEnd = cutoff.plusMillis(1);

        int generated = 0;
        int present = 0;
        String after = null;
        while (true) {
            List<AccountProjectionView> page = projection.findPage(after, PAGE_SIZE);
            if (page.isEmpty()) {
                break;
            }
            for (AccountProjectionView account : page) {
                ClosingSnapshotView snapshot = new ClosingSnapshotView(
                        account.accountId(),
                        command.businessDate().date(),
                        statementQuery.balanceBefore(account.accountId(), exclusiveEnd),
                        account.heldCents(),
                        CURRENCY,
                        cutoff);
                if (snapshotPort.save(snapshot)) {
                    generated++;
                } else {
                    present++;
                }
            }
            after = page.get(page.size() - 1).accountId();
            if (page.size() < PAGE_SIZE) {
                break;
            }
        }
        return new GenerateSnapshotResult(command.businessDate(), generated, present, generated == 0);
    }
}
