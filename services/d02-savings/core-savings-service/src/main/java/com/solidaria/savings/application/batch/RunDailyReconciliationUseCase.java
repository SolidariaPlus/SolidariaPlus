package com.solidaria.savings.application.batch;

import com.solidaria.savings.application.AccountProjectionView;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.ReconciliationAlertPort;
import com.solidaria.savings.application.port.output.StatementQueryPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Daily check that {@code SUM(savings_accounts.balance_cents) == total_deposits_control.total_cents} and that every
 * account projection equals the sum of its ledger (RNF-03-05). A mismatch raises a critical alert; it never corrects
 * anything, because deciding which side is right is a human decision.
 */
@Service
public class RunDailyReconciliationUseCase {

    static final int PAGE_SIZE = 500;
    private static final String CURRENCY = "USD";

    private final AccountProjectionPort projection;
    private final TotalDepositsControlPort totalDeposits;
    private final StatementQueryPort statementQuery;
    private final ReconciliationAlertPort alert;

    public RunDailyReconciliationUseCase(
            AccountProjectionPort projection,
            TotalDepositsControlPort totalDeposits,
            StatementQueryPort statementQuery,
            ReconciliationAlertPort alert) {
        this.projection = projection;
        this.totalDeposits = totalDeposits;
        this.statementQuery = statementQuery;
        this.alert = alert;
    }

    /** {@code expectedTotal} is the control total, {@code actualTotal} the sum of the account balances. */
    public record ReconciliationResult(
            boolean balanced, MoneyAmount expectedTotal, MoneyAmount actualTotal, List<String> mismatchedAccounts) {}

    public record MoneyAmount(long minorUnits, String currencyCode) {}

    // One snapshot for the whole pass, so a movement committed meanwhile cannot look like a mismatch
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconciliationResult execute() {
        long control = totalDeposits.currentTotal().cents();
        long ledgerSum = projection.sumBalanceCents();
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

        boolean balanced = control == ledgerSum && mismatched.isEmpty();
        if (!balanced) {
            alert.criticalMismatch(control, ledgerSum, List.copyOf(mismatched));
        }
        return new ReconciliationResult(
                balanced,
                new MoneyAmount(control, CURRENCY),
                new MoneyAmount(ledgerSum, CURRENCY),
                List.copyOf(mismatched));
    }
}
