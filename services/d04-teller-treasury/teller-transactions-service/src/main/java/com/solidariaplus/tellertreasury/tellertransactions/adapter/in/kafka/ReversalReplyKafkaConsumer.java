package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.kafka;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import java.util.Map;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Replies of MS-04 and MS-07 to the reversal saga (RF-08-12). */
@Component
@InboundAdapter
public class ReversalReplyKafkaConsumer {

    static final String CONTRIBUTION = "ec.solidariaplus.deposits.PaymentReversalCompleted.v1";
    static final String LOAN = "ec.solidariaplus.loans.PaymentReversalCompleted.v1";

    private static final Map<String, CompensationStep> STEPS =
            Map.of(CONTRIBUTION, CompensationStep.CONTRIBUTION_PAYMENT, LOAN, CompensationStep.LOAN_PAYMENT);

    private final ApplyReversalReplyUseCase replies;
    private final JsonMapper mapper;

    public ReversalReplyKafkaConsumer(ApplyReversalReplyUseCase replies, JsonMapper mapper) {
        this.replies = replies;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = {
                "${solidaria.teller.kafka.topics.contribution-events:interest-and-contributions.events}",
                "${solidaria.teller.kafka.topics.portfolio-events:portfolio-recovery.events}"
            },
            groupId = "teller-transactions-reversal-replies")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        CompensationStep step = STEPS.get(event.type());
        if (step == null) {
            return;
        }
        boolean completed = completed(event.requiredText("outcome"));
        BrokenRules.run(() -> replies.apply(new ApplyReversalReplyUseCase.Reply(
                event.id(),
                event.type(),
                new ReversalId(event.requiredUuid("reversalId")),
                step,
                event.requiredUuid("paymentId"),
                completed,
                event.optionalText("errorCode"))));
    }

    private static boolean completed(String outcome) {
        return switch (outcome) {
            case "COMPLETED" -> true;
            case "FAILED" -> false;
            default -> throw new IllegalArgumentException("Unknown outcome " + outcome);
        };
    }
}
