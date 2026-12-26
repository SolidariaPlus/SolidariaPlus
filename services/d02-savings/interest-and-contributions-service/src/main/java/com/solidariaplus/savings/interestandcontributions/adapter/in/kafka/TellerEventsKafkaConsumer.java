package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReceivePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReversePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Contribution payments and reversals of MS-08 (RF-04-08, RF-04-09). */
@Component
@InboundAdapter
public class TellerEventsKafkaConsumer {

    static final String RECEIVED = "ec.solidariaplus.cash.ContributionPaymentReceived.v1";
    static final String REVERSED = "ec.solidariaplus.cash.ContributionPaymentReversed.v1";

    private final ReceivePaymentUseCase receive;
    private final ReversePaymentUseCase reverse;
    private final JsonMapper mapper;

    public TellerEventsKafkaConsumer(ReceivePaymentUseCase receive, ReversePaymentUseCase reverse, JsonMapper mapper) {
        this.receive = receive;
        this.reverse = reverse;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.contributions.kafka.topics.teller-events:teller-transactions.events}",
            groupId = "interest-and-contributions-teller-events")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        try {
            if (RECEIVED.equals(event.type())) {
                receive.receive(new ReceivePaymentUseCase.Command(
                        event.id(),
                        event.requiredUuid("paymentId"),
                        event.requiredUuid("transactionId"),
                        event.requiredUuid("memberId"),
                        MoneyCents.of(event.requiredPositiveLong("amountCents")),
                        event.requiredInstant("occurredAt")));
            } else if (REVERSED.equals(event.type())) {
                reverse.reverse(new ReversePaymentUseCase.Command(
                        event.id(),
                        event.requiredUuid("reversalId"),
                        event.requiredUuid("paymentId"),
                        event.requiredUuid("transactionId"),
                        event.requiredInstant("occurredAt")));
            }
        } catch (DomainException e) {
            // An unknown member may still arrive from MS-01: retry. Any other rule never changes.
            if (e.code() == DomainException.Code.MEMBER_NOT_FOUND) {
                throw e;
            }
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }
}
