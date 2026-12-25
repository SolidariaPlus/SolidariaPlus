package com.solidariaplus.savings.interestandcontributions.application.port.in;

import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.util.UUID;

/** Settles the dues of a member with a collection of MS-08 (RF-04-08). */
public interface ReceivePaymentUseCase {

    record Command(
            String eventId, UUID paymentId, UUID transactionId, UUID memberId, MoneyCents amount, Instant occurredAt) {}

    void receive(Command command);
}
