package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Display data of MS-07. */
public interface LoanPayablePort {

    record LoanPayable(
            UUID loanId, MoneyCents payableToday, MoneyCents payoff, LocalDate nextDueDate, int daysPastDue) {}

    /** Empty when MS-07 cannot answer. */
    Optional<List<LoanPayable>> amountPayable(MemberId memberId);
}
