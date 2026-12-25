package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.interest.DailyAccrual;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** Daily accruals, unique by account and date. */
public interface AccrualPort {

    record AccountTotal(UUID accountId, BigDecimal accruedCents) {}

    record Total(BigDecimal accruedCents, int accountsCount) {}

    /** False when the account already has an accrual for that date. */
    boolean saveIfAbsent(UUID runId, DailyAccrual accrual);

    /** Accounts of the month after {@code afterAccountId} (null for the first), ordered by id. */
    List<AccountTotal> monthlyTotals(YearMonth month, UUID afterAccountId, int size);

    Total totalOfDate(LocalDate date);

    Total totalOfMonth(YearMonth month);
}
