package com.solidariaplus.membership.membermanagement.domain.error;

public class IdempotencyKeyReusedException extends DomainException {
    public IdempotencyKeyReusedException(String idempotencyKey) {
        super("IDEMPOTENCY_KEY_REUSED", "Idempotency key already used: " + idempotencyKey);
    }
}
