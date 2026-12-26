package com.solidariaplus.savings.interestandcontributions.application.query;

import com.solidariaplus.savings.interestandcontributions.application.port.in.GetInterestReconciliationUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MonthlyCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestReconciliation;
import java.time.YearMonth;

public class InterestReconciliationService implements GetInterestReconciliationUseCase {

    private final AccrualPort accruals;
    private final MonthlyCreditPort credits;
    private final TransactionPort transactions;

    public InterestReconciliationService(
            AccrualPort accruals, MonthlyCreditPort credits, TransactionPort transactions) {
        this.accruals = accruals;
        this.credits = credits;
        this.transactions = transactions;
    }

    @Override
    public InterestReconciliation reconcile(YearMonth periodMonth) {
        return transactions.inTransaction(() -> {
            AccrualPort.Total accrued = accruals.totalOfMonth(periodMonth);
            return new InterestReconciliation(
                    periodMonth, accrued.accruedCents(), credits.totalOfMonth(periodMonth), accrued.accountsCount());
        });
    }
}
