package com.solidaria.savings.application.batch;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ReconciliationAlertPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Daily check that every account projection equals the sum of its ledger (RNF-03-05). A mismatch raises a critical
 * alert; it never corrects anything, because deciding which side is right is a human decision.
 */
@Service
public class RunDailyReconciliationUseCase {

    static final int PAGE_SIZE = 500;

    private final AccountProjectionPort projection;
    private final StatementQueryPort statementQuery;
    private final ReconciliationAlertPort alert;

    public RunDailyReconciliationUseCase(
            AccountProjectionPort projection, StatementQueryPort statementQuery, ReconciliationAlertPort alert) {
        this.projection = projection;
        this.statementQuery = statementQuery;
        this.alert = alert;
    }

    public record ReconciliationResult(boolean balanced, List<String> mismatchedAccounts) {}

    // One snapshot for the whole pass, so a movement committed meanwhile cannot look like a mismatch
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconciliationResult execute() {
        Instant until = Instant.now();

        List<String> mismatched = new ArrayList<>();
        String after = null;
        while (true) {
            List<AccountProjectionView> page = projection.findPage(after, PAGE_SIZE);
            if (page.isEmpty()) {
                break;
            }
            for (AccountProjectionView account : page) {
                if (account.balanceCents() != statementQuery.balanceBefore(account.accountId(), until)) {
                    mismatched.add(account.accountId());
                }
            }
            after = page.get(page.size() - 1).accountId();
            if (page.size() < PAGE_SIZE) {
                break;
            }
        }

        boolean balanced = mismatched.isEmpty();
        if (!balanced) {
            alert.criticalMismatch(List.copyOf(mismatched));
        }
        return new ReconciliationResult(balanced, List.copyOf(mismatched));
    }
}
