package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalAuthorization;
import java.util.UUID;

public interface RecordWithdrawalUseCase {

    record Command(
            UUID idempotencyKey,
            Subject teller,
            MemberId memberId,
            MoneyCents amount,
            WithdrawalAuthorization authorization) {}

    Transaction record(Command command);
}
