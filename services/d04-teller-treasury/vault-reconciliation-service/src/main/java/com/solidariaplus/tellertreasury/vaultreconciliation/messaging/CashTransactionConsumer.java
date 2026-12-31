package com.solidariaplus.tellertreasury.vaultreconciliation.messaging;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.ExpectedCashService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Cash movements of the teller window. A reversal arrives with its direction already inverted. */
@Component
public class CashTransactionConsumer {

    static final String RECORDED = "ec.solidariaplus.cash.CashTransactionRecorded.v1";

    private final ExpectedCashService expectedCash;
    private final JsonMapper mapper;

    public CashTransactionConsumer(ExpectedCashService expectedCash, JsonMapper mapper) {
        this.expectedCash = expectedCash;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.vault.kafka.topics.teller-events:teller-transactions.events}",
            groupId = "vault-reconciliation-cash")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!RECORDED.equals(event.type())) {
            return;
        }
        long cents = event.requiredCents("totalCents");
        long change = switch (event.requiredText("direction")) {
            case "IN" -> cents;
            case "OUT" -> -cents;
            default -> throw new IllegalArgumentException("Unknown direction");
        };
        expectedCash.apply(event.id(), event.type(), event.requiredUuid("sessionId"), change);
    }
}
