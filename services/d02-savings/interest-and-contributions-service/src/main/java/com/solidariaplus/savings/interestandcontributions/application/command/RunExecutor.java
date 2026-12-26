package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunMonitorPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Life cycle of a run: a completed one has no effect (RN-02-14) and a failed or interrupted one resumes from its
 * checkpoint (RF-04-14). The body commits its progress and completes the run.
 */
public final class RunExecutor {

    private final RunPort runs;
    private final TransactionPort transactions;
    private final RunMonitorPort monitor;
    private final Auditor auditor;
    private final Clock clock;

    public RunExecutor(
            RunPort runs, TransactionPort transactions, RunMonitorPort monitor, AuditPort audit, Clock clock) {
        this.runs = runs;
        this.transactions = transactions;
        this.monitor = monitor;
        this.auditor = new Auditor(audit, clock);
        this.clock = clock;
    }

    Run execute(RunType type, String key, UnaryOperator<Run> body) {
        Optional<Run> existing = transactions.inTransaction(() -> runs.find(type, key));
        if (existing.filter(Run::isCompleted).isPresent()) {
            Run done = existing.get();
            transactions.run(() ->
                    auditor.system(type + "_NO_EFFECT", "RUN", done.runId().toString(), null));
            monitor.noEffect(done);
            return done;
        }
        Run run = existing.orElseGet(() -> save(Run.start(UUID.randomUUID(), type, key, clock.instant())));
        try {
            Run completed = body.apply(run);
            monitor.completed(completed);
            return completed;
        } catch (RuntimeException e) {
            Run failed = save(transactions
                    .inTransaction(() -> runs.find(type, key))
                    .orElse(run)
                    .fail(clock.instant()));
            monitor.failed(failed, e);
            throw e;
        }
    }

    /** Saves the progress; call inside the transaction of the work it describes. */
    Run advance(Run run, UUID lastCompleted, long count) {
        Run advanced = run.advance(lastCompleted, count);
        runs.save(advanced);
        return advanced;
    }

    /** Completes the run; call inside the transaction of its last effect. */
    Run complete(Run run) {
        Run completed = run.complete(clock.instant());
        runs.save(completed);
        auditor.system(run.type().name(), "RUN", run.runId().toString(), null);
        return completed;
    }

    private Run save(Run run) {
        transactions.run(() -> runs.save(run));
        return run;
    }
}
