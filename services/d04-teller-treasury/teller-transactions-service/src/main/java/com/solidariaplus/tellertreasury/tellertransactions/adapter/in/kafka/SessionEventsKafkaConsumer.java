package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.kafka;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ReplicateSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Till sessions of MS-09 (RF-08-02). */
@Component
@InboundAdapter
public class SessionEventsKafkaConsumer {

    static final String OPENED = "ec.solidariaplus.cash.SessionOpened.v1";
    static final String CLOSED = "ec.solidariaplus.cash.SessionClosed.v1";

    private final ReplicateSessionUseCase replicate;
    private final JsonMapper mapper;

    public SessionEventsKafkaConsumer(ReplicateSessionUseCase replicate, JsonMapper mapper) {
        this.replicate = replicate;
        this.mapper = mapper;
    }

    @KafkaListener(
            topics = "${solidaria.teller.kafka.topics.vault-events:vault-reconciliation.events}",
            groupId = "teller-transactions-sessions")
    public void consume(String message) {
        CloudEventEnvelope event = CloudEventEnvelope.parse(mapper, message);
        BrokenRules.run(() -> {
            if (OPENED.equals(event.type())) {
                replicate.opened(event.id(), session(event));
            } else if (CLOSED.equals(event.type())) {
                replicate.closed(
                        event.id(), new SessionId(event.requiredUuid("sessionId")), event.requiredInstant("closedAt"));
            }
        });
    }

    private static TillSession session(CloudEventEnvelope event) {
        return TillSession.open(
                new SessionId(event.requiredUuid("sessionId")),
                new Subject(event.requiredText("tellerSub")),
                event.requiredText("stationId"),
                new MoneyCents(event.requiredLong("openingCashCents")),
                event.requiredDate("businessDate"),
                event.requiredInstant("openedAt"));
    }
}
