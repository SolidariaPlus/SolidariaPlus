package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.in.AccountCommandUseCase;
import com.solidaria.savings.domain.Movement;
import java.math.BigInteger;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class AccountCommandUseCaseImpl implements AccountCommandUseCase {

    @Override
    public String creditAccount(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public String debitAccount(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            String descriptionCode,
            String idempotencyKey,
            String actorRef) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public String placeHold(
            String accountId,
            BigInteger amountMinorUnits,
            String currencyCode,
            Instant expiresAt,
            String reasonCode,
            String idempotencyKey,
            String actorRef) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public String releaseHold(String holdId, String idempotencyKey, String actorRef) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }

    @Override
    public Movement getMovementByIdempotencyKey(String idempotencyKey) {
        throw new UnsupportedOperationException("Not implemented in scaffold");
    }
}
