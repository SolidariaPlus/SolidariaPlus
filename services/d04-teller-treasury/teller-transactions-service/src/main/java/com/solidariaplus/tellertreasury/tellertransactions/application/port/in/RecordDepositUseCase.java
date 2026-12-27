package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;

/** A collection made of one savings deposit (RF-08-01). */
public interface RecordDepositUseCase {

    Transaction deposit(RecordCollectionUseCase.Command command);
}
