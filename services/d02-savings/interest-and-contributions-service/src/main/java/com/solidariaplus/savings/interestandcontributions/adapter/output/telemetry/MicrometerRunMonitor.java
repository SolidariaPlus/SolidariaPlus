package com.solidariaplus.savings.interestandcontributions.adapter.output.telemetry;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunMonitorPort;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Counts the runs; a failure is logged as an error, which Sentry turns into an alarm. */
@Component
@PersistenceAdapter
public class MicrometerRunMonitor implements RunMonitorPort {

    private static final Logger LOG = LoggerFactory.getLogger(MicrometerRunMonitor.class);
    static final String RUNS = "solidaria.contributions.runs";

    private final MeterRegistry registry;

    public MicrometerRunMonitor(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void completed(Run run) {
        count(run, "completed");
        LOG.info(
                "Run {} {} completed: {} created, {} failed attempts",
                run.type(),
                run.key(),
                run.processed(),
                run.failed());
    }

    @Override
    public void noEffect(Run run) {
        count(run, "no_effect");
        LOG.info("Run {} {} was already completed; nothing changed", run.type(), run.key());
    }

    @Override
    public void failed(Run run, RuntimeException cause) {
        count(run, "failed");
        LOG.error("Run {} {} failed after {} rows", run.type(), run.key(), run.processed(), cause);
    }

    @Override
    public void warning(String message) {
        LOG.warn(message);
    }

    private void count(Run run, String outcome) {
        registry.counter(RUNS, "type", run.type().name(), "outcome", outcome).increment();
    }
}
