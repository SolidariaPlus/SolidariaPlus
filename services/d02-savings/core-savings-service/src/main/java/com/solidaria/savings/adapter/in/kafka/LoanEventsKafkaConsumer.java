package com.solidaria.savings.adapter.in.kafka;

import com.solidaria.savings.application.command.ReleaseHoldUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumes {@code loan-origination.events}. {@code LoanClosed} releases the collateral hold of the loan (RN-03-19);
 * a redelivery finds the hold released and does nothing.
 */
@Component
public class LoanEventsKafkaConsumer {

    static final String LOAN_CLOSED = "ec.solidariaplus.loans.LoanClosed.v1";

    private static final Logger LOG = LoggerFactory.getLogger(LoanEventsKafkaConsumer.class);

    private final ReleaseHoldUseCase releaseHold;
    private final JsonMapper mapper;

    public LoanEventsKafkaConsumer(ReleaseHoldUseCase releaseHold, JsonMapper mapper) {
        this.releaseHold = releaseHold;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${savings.kafka.topics.loan-events:loan-origination.events}",
            groupId = "${savings.kafka.groups.loan-events:core-savings-loan-events}")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        if (!"loanclosed".equals(event.name())) {
            LOG.debug("Ignoring event of type {}", event.type());
            return;
        }
        releaseHold.releaseCollateralOfClosedLoan(new ReleaseHoldUseCase.LoanClosedCommand(
                event.requiredTextAny("loanId", "loanRef"),
                event.requiredTextAny("memberId", "memberRef"),
                event.requiredInstant("closedAt")));
    }
}
