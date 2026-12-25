package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.in.EvaluateArrearsUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsEvaluation;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Daily sweep of the members with dues past the grace period (RF-04-10). */
public class ArrearsEvaluationService implements EvaluateArrearsUseCase {

    private final DuePort dues;
    private final ArrearsUpdater arrears;
    private final TransactionPort transactions;
    private final ContributionsSettings settings;

    public ArrearsEvaluationService(
            DuePort dues, ArrearsUpdater arrears, TransactionPort transactions, ContributionsSettings settings) {
        this.dues = dues;
        this.arrears = arrears;
        this.transactions = transactions;
        this.settings = settings;
    }

    @Override
    public int evaluate(LocalDate today) {
        LocalDate limit = today.minusDays(settings.arrearsGraceDays());
        int entered = 0;
        UUID after = null;
        List<UUID> page;
        do {
            UUID from = after;
            page = transactions.inTransaction(() -> dues.membersWithUnpaidDuesBefore(limit, from, settings.pageSize()));
            for (UUID memberId : page) {
                if (transactions.inTransaction(() -> arrears.update(memberId)) == ArrearsEvaluation.Change.ENTERED) {
                    entered++;
                }
                after = memberId;
            }
        } while (page.size() == settings.pageSize());
        return entered;
    }
}
