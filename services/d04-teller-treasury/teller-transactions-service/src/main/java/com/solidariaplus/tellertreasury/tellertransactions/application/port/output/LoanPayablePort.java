package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import java.util.UUID;

/** MS-07, not implemented yet. */
public interface LoanPayablePort {

    MoneyCents amountPayable(UUID loanId);
}
