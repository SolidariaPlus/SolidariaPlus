package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** Gives one due to each active member, page by page, and completes the run. */
public final class DueIssuer {

    private final RunExecutor runs;
    private final MemberReplicaPort members;
    private final DuePort dues;
    private final TransactionPort transactions;
    private final int pageSize;

    public DueIssuer(
            RunExecutor runs,
            MemberReplicaPort members,
            DuePort dues,
            TransactionPort transactions,
            ContributionsSettings settings) {
        this.runs = runs;
        this.members = members;
        this.dues = dues;
        this.transactions = transactions;
        this.pageSize = settings.pageSize();
    }

    /** The run counts the dues created; {@code onComplete} runs in the transaction that completes it. */
    Run issue(Run run, Function<UUID, Due> dueOf, Consumer<Run> onComplete) {
        Run current = run;
        List<UUID> page;
        do {
            Run before = current;
            page = transactions.inTransaction(() -> members.activeMembers(before.checkpoint(), pageSize));
            if (!page.isEmpty()) {
                List<UUID> memberIds = page;
                current = transactions.inTransaction(() -> {
                    long created = memberIds.stream()
                            .filter(memberId -> dues.saveIfAbsent(before.runId(), dueOf.apply(memberId)))
                            .count();
                    return runs.advance(before, memberIds.getLast(), created);
                });
            }
        } while (page.size() == pageSize);
        Run last = current;
        return transactions.inTransaction(() -> {
            onComplete.accept(last);
            return runs.complete(last);
        });
    }
}
