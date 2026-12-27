package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import java.util.List;
import java.util.UUID;

/** Deposits and combined collections (RF-08-01, RF-08-06 to RF-08-08). */
public interface RecordCollectionUseCase {

    record Command(
            UUID idempotencyKey,
            Subject teller,
            MemberId memberId,
            MoneyCents cashReceived,
            List<TransactionItem> items) {}

    Transaction record(Command command);
}
