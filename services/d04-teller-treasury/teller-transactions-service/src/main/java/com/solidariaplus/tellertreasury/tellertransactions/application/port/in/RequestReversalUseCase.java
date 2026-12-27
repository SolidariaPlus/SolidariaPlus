package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;

public interface RequestReversalUseCase {

    Reversal request(TransactionId transactionId, String reason, Subject teller);
}
