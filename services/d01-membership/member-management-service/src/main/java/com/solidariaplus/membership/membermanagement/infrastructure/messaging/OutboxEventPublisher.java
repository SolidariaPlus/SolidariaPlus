package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import com.solidariaplus.membership.membermanagement.domain.event.DomainEvent;
import com.solidariaplus.membership.membermanagement.domain.model.PublishedEvent;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.PublishedEventsPort;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/** Writes each event to the outbox as the CloudEvent that will be sent (ADR-001, KAN-15 section 3.3). */
@Component
public class OutboxEventPublisher implements EventPublisherPort, PublishedEventsPort {
    private static final Object TRANSACTION_CORRELATION = new Object();

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final Clock clock;

    public OutboxEventPublisher(JdbcClient jdbc, JsonMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(DomainEvent event) {
        UUID eventId = Uuids.v7();
        Instant now = clock.instant();
        String name = event.getClass().getSimpleName();
        Map<String, Object> cloudEvent = new LinkedHashMap<>();
        cloudEvent.put("specversion", "1.0");
        cloudEvent.put("id", eventId);
        cloudEvent.put("source", "/services/member-management-service");
        cloudEvent.put("type", "ec.solidariaplus." + event.context() + "." + name + ".v1");
        cloudEvent.put("subject", event.key());
        cloudEvent.put("time", now);
        cloudEvent.put("datacontenttype", "application/json");
        cloudEvent.put("dataschema", "urn:solidariaplus:schema:" + event.context() + ":" + name + ":v1");
        CorrelationContext.Ids ids = CorrelationContext.current();
        cloudEvent.put("correlationid", ids != null ? ids.correlationId() : transactionCorrelationId());
        if (ids != null && ids.causationId() != null) {
            cloudEvent.put("causationid", ids.causationId());
        }
        cloudEvent.put("data", event);
        jdbc.sql("""
                        INSERT INTO outbox (event_id, topic, event_type, event_key, payload, created_at)
                        VALUES (:id, :topic, :type, :key, :payload, :createdAt)
                        """)
                .param("id", eventId)
                .param("topic", event.topic())
                .param("type", name)
                .param("key", event.key())
                .param("payload", mapper.writeValueAsString(cloudEvent))
                .param("createdAt", Timestamp.from(now))
                .update();
    }

    /**
     * Without a request or a consumed record, the events of one transaction still share one id: it is
     * bound to the transaction and released when it ends.
     */
    private static UUID transactionCorrelationId() {
        Object bound = TransactionSynchronizationManager.getResource(TRANSACTION_CORRELATION);
        if (bound instanceof UUID id) {
            return id;
        }
        UUID id = Uuids.v7();
        TransactionSynchronizationManager.bindResource(TRANSACTION_CORRELATION, id);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(TRANSACTION_CORRELATION);
            }
        });
        return id;
    }

    @Override
    public Optional<PublishedEvent> lastPublished() {
        return jdbc.sql("""
                        SELECT event_id, created_at FROM outbox
                        WHERE published_at IS NOT NULL AND topic = 'member-management.events'
                          AND event_type <> 'EligibilityHeartbeat'
                        ORDER BY created_at DESC, event_id DESC LIMIT 1
                        """)
                .query((row, index) -> new PublishedEvent(
                        row.getObject("event_id", UUID.class),
                        row.getTimestamp("created_at").toInstant()))
                .optional();
    }
}
