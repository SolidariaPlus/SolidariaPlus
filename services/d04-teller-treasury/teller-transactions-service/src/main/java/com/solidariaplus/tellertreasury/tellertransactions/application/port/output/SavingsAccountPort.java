package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import java.util.UUID;

/** MS-03. {@code IN} credits the account and {@code OUT} debits it. */
public interface SavingsAccountPort {

    record Movement(UUID idempotencyKey, MemberId memberId, Direction direction, MoneyCents amount) {}

    sealed interface Outcome {
        record Recorded(UUID movementId) implements Outcome {}

        record Rejected(String errorCode) implements Outcome {}

        record NoAnswer() implements Outcome {}

        record NotFound() implements Outcome {}
    }

    Outcome record(Movement movement);

    Outcome findByIdempotencyKey(UUID idempotencyKey);
}
