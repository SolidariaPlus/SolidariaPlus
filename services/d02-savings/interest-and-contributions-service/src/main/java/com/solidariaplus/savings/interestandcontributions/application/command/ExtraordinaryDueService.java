package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Due approved by an assembly, for every active member (RF-04-07). The minutes number is the run key. */
public class ExtraordinaryDueService implements IssueExtraordinaryDueUseCase {

    private final RunExecutor runs;
    private final DueIssuer issuer;
    private final Auditor auditor;
    private final Clock clock;

    public ExtraordinaryDueService(RunExecutor runs, DueIssuer issuer, AuditPort audit, Clock clock) {
        this.runs = runs;
        this.issuer = issuer;
        this.auditor = new Auditor(audit, clock);
        this.clock = clock;
    }

    @Override
    public Result issue(Command command) {
        command.minutes().requireNotAfter(BusinessCalendar.dateOf(clock.instant()));
        if (command.amount().isZero()) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, "The amount must be positive");
        }
        AtomicBoolean executed = new AtomicBoolean();
        Run run = runs.execute(RunType.EXTRAORDINARY_DUES, command.minutes().number(), started -> {
            executed.set(true);
            return issuer.issue(
                    started,
                    memberId -> Due.extraordinary(
                            UUID.randomUUID(), memberId, command.amount(), command.dueDate(), command.minutes()),
                    last -> auditor.board(
                            "ISSUE_EXTRAORDINARY_DUE",
                            command.actor(),
                            "DUE_BATCH",
                            command.minutes().number(),
                            command.amount().cents()));
        });
        int issued = Math.toIntExact(run.processed());
        return executed.get() ? new Result(issued, 0) : new Result(0, issued);
    }
}
