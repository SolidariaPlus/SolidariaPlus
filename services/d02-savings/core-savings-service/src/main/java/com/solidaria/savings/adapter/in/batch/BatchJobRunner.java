package com.solidaria.savings.adapter.in.batch;

import com.solidaria.savings.application.batch.GenerateClosingBalanceSnapshotUseCase;
import com.solidaria.savings.application.batch.RunDailyReconciliationUseCase;
import com.solidaria.savings.domain.BusinessDate;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Batch job runners for closing balance snapshots and daily reconciliation.
 * These are invoked via Kubernetes CronJobs (§6.3) or Spring @Scheduled triggers.
 *
 * <p>RF-03-09: Daily closing balance snapshots.
 * <p>RNF-03-05: Daily balance parity verification.
 */
@Component
public class BatchJobRunner {

    private final GenerateClosingBalanceSnapshotUseCase snapshotUseCase;
    private final RunDailyReconciliationUseCase reconciliationUseCase;

    public BatchJobRunner(
            GenerateClosingBalanceSnapshotUseCase snapshotUseCase,
            RunDailyReconciliationUseCase reconciliationUseCase) {
        this.snapshotUseCase = snapshotUseCase;
        this.reconciliationUseCase = reconciliationUseCase;
    }

    /**
     * Scheduled task to generate daily closing balance snapshots.
     * Runs daily at 00:00 server time.
     */
    @Scheduled(cron = "${savings.snapshot.daily-cron:0 0 0 * * *}")
    public void generateDailySnapshots() {
        var command = new GenerateClosingBalanceSnapshotUseCase.GenerateSnapshotCommand(
                BusinessDate.fromUtcInstant(Instant.now()));
        snapshotUseCase.execute(command);
    }

    /**
     * Scheduled task to run daily reconciliation.
     * Runs daily at 01:00 server time.
     * Asserts SUM(savings_accounts.balance_cents) == total_deposits_control.total_cents.
     * Emits critical alert telemetry on mismatch.
     */
    @Scheduled(cron = "${savings.reconciliation.daily-cron:0 0 1 * * *}")
    public void runDailyReconciliation() {
        reconciliationUseCase.execute();
    }
}
