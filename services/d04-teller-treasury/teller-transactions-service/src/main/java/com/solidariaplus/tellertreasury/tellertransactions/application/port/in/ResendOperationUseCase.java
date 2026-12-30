package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;

/** Sends an unanswered operation again, with the token of its teller (RF-08-05). */
public interface ResendOperationUseCase {

    Transaction resend(TransactionId id, Subject teller);
}
