package com.solidaria.savings.adapter.in.batch;

import com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase;
import com.solidaria.savings.application.batch.RunDailyReconciliationUseCase;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily jobs, scheduled in the business time zone America/Guayaquil. Both are idempotent and only read or add rows
 * that are never changed afterwards, so several pods running the same job do no harm.
 *
 * <p>RF-03-09: closing balance of the day that just ended. RNF-03-05: parity of the balances with the control total.
 */
@Component
public class BatchJobRunner {

    private static final Logger LOG = LoggerFactory.getLogger(BatchJobRunner.class);
    private static final String ZONE = "America/Guayaquil";

    private final GenerateClosingBalanceSnapshotUseCase snapshotUseCase;
    private final RunDailyReconciliationUseCase reconciliationUseCase;

    public BatchJobRunner(
            GenerateClosingBalanceSnapshotUseCase snapshotUseCase,
            RunDailyReconciliationUseCase reconciliationUseCase) {
        this.snapshotUseCase = snapshotUseCase;
        this.reconciliationUseCase = reconciliationUseCase;
    }

    /** Just after midnight: snapshots the business day that ended a moment ago. */
    @Scheduled(cron = "${savings.snapshot.daily-cron:0 1 0 * * *}", zone = ZONE)
    public void generateDailySnapshots() {
        generateSnapshotsFor(BusinessDate.fromUtcInstant(Instant.now()).plusDays(-1));
    }

    /** Re-runs the snapshots of a day, for example after an outage; existing snapshots are kept. */
    public GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotResult generateSnapshotsFor(BusinessDate day) {
        var result = snapshotUseCase.execute(new GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotCommand(day));
        LOG.info(
                "Closing snapshots of {}: {} created, {} already present",
                day.date(),
                result.snapshotsGenerated(),
                result.alreadyPresent());
        return result;
    }

    /** After the snapshots; a mismatch raises the critical alert inside the use case. */
    @Scheduled(cron = "${savings.reconciliation.daily-cron:0 30 0 * * *}", zone = ZONE)
    public void runDailyReconciliation() {
        var result = reconciliationUseCase.execute();
        LOG.info("Daily reconciliation finished: balanced={}", result.balanced());
    }
}
