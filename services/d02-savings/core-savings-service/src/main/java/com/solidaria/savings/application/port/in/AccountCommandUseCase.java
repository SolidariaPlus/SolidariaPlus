package com.solidaria.savings.application.port.in;

import com.solidaria.savings.domain.Movement;
import java.math.BigInteger;
import java.time.Instant;

public interface AccountCommandUseCase {

    String creditAccount(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef);

    String debitAccount(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef);

    String placeHold(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            Instant expiresAt,
            String reasonCode,
            String idempotencyKey,
            String actorRef);

    String releaseHold(String holdId, String idempotencyKey, String actorRef);

    Movement getMovementByIdempotencyKey(String idempotencyKey);
}
