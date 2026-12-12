package com.solidaria.savings.adapter.output.telemetry;

import com.solidaria.savings.application.port.output.ReconciliationAlertPort;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Critical alert of a failed reconciliation: an ERROR log (picked up by Sentry and the log pipeline) and the counter
 * {@code savings.reconciliation.mismatch}, which the Prometheus alert rule watches (RNF-03-05).
 */
@Component
public class TelemetryReconciliationAlertAdapter implements ReconciliationAlertPort {

    private static final Logger LOG = LoggerFactory.getLogger(TelemetryReconciliationAlertAdapter.class);
    private static final int MAX_LISTED_ACCOUNTS = 20;

    private final ObjectProvider<MeterRegistry> registry;

    public TelemetryReconciliationAlertAdapter(ObjectProvider<MeterRegistry> registry) {
        this.registry = registry;
    }

    @Override
    public void criticalMismatch(long controlTotalCents, long ledgerTotalCents, List<String> mismatchedAccounts) {
        LOG.error(
                "CRITICAL reconciliation mismatch: total_deposits_control={} sum(balance)={} difference={}"
                        + " mismatchedAccounts={} {}",
                controlTotalCents,
                ledgerTotalCents,
                ledgerTotalCents - controlTotalCents,
                mismatchedAccounts.size(),
                mismatchedAccounts.stream().limit(MAX_LISTED_ACCOUNTS).toList());
        MeterRegistry meters = registry.getIfAvailable();
        if (meters != null) {
            meters.counter("savings.reconciliation.mismatch").increment();
        }
    }
}
