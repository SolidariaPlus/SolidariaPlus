package com.solidaria.savings.adapter.in.amqp;

import com.solidaria.savings.application.command.ApplyInterestCreditUseCase;
import com.solidaria.savings.domain.MoneyCents;
import java.time.Instant;
import java.util.Map;

/**
 * AMQP consumer for interest credit commands from MS-04.
 * Consumes InterestCreditCommand with manual acknowledgment,
 * dead-letter wait queues (1m, 2m, 5m, 15m), and DLQ routing (ADR-122).
 *
 * <p>ADR-122: AMQP dead-letter configuration for interest credit commands.
 * <p>Wire this class to a Spring AMQP {@link org.springframework.amqp.rabbit.annotation.RabbitListener}
 * container in the infrastructure configuration.
 */
public class InterestCreditRabbitConsumer {

    private final ApplyInterestCreditUseCase applyInterestUseCase;

    public InterestCreditRabbitConsumer(ApplyInterestCreditUseCase applyInterestUseCase) {
        this.applyInterestUseCase = applyInterestUseCase;
    }

    public void consumeInterestCreditCommand(Map<String, Object> payload) {
        try {
            String commandId = (String) payload.get("commandId");
            String accountRef = (String) payload.get("accountRef");
            String memberRef = (String) payload.get("memberRef");
            Number amountMinorUnits = (Number) payload.get("amountMinorUnits");
            String currencyCode = (String) payload.get("currencyCode");
            String idempotencyKey = (String) payload.get("idempotencyKey");
            String requestedAt = (String) payload.get("requestedAt");

            var command = new ApplyInterestCreditUseCase.ApplyInterestCommand(
                    commandId,
                    accountRef,
                    memberRef,
                    MoneyCents.of(amountMinorUnits.longValue()),
                    currencyCode,
                    requestedAt != null ? Instant.parse(requestedAt) : Instant.now());

            applyInterestUseCase.execute(command);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
