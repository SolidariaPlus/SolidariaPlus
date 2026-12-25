package com.solidariaplus.savings.interestandcontributions.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Restores the dues settled by a reversed collection (RF-04-09). */
public interface ReversePaymentUseCase {

    record Command(String eventId, UUID reversalId, UUID paymentId, UUID transactionId, Instant occurredAt) {}

    void reverse(Command command);
}
