package com.solidariaplus.tellertreasury.tellertransactions.application.port.in;

import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import java.util.UUID;

/** Reply of MS-04 or MS-07 to the reversal saga. */
public interface ApplyReversalReplyUseCase {

    record Reply(
            UUID eventId,
            String eventType,
            ReversalId reversalId,
            CompensationStep step,
            UUID paymentId,
            boolean completed,
            String errorCode) {}

    void apply(Reply reply);
}
