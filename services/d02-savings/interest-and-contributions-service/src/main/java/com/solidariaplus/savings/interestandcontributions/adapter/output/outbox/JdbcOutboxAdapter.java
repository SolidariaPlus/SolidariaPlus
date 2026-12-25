package com.solidariaplus.savings.interestandcontributions.adapter.output.outbox;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Stores events and audit records in the transaction of the change (ADR-001); the relay publishes them. */
@Repository
@PersistenceAdapter
public class JdbcOutboxAdapter implements OutboxPort, AuditPort {

    static final String EVENTS_TOPIC = "interest-and-contributions.events";
    static final String AUDIT_TOPIC = "audit.records";
    private static final String DEPOSITS = "ec.solidariaplus.deposits.";
    private static final String AUDIT_TYPE = "ec.solidariaplus.compliance.AuditRecord.v1";

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final ObjectProvider<Tracer> tracer;

    public JdbcOutboxAdapter(JdbcClient jdbc, JsonMapper mapper, ObjectProvider<Tracer> tracer) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.tracer = tracer;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(List<DomainEvent> events) {
        events.forEach(event -> insert(
                UUID.randomUUID(),
                DEPOSITS + event.name() + ".v1",
                EVENTS_TOPIC,
                event.key(),
                data(event),
                Instant.now()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditPort.Entry entry) {
        UUID id = UUID.randomUUID();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("recordId", id.toString());
        data.put("recordType", "ACTION");
        data.put("action", entry.action());
        data.put("actorSub", entry.actor());
        data.put("actorRole", entry.actorRole());
        data.put("entityType", entry.entityType());
        data.put("entityId", entry.entityId());
        if (entry.amountCents() != null) {
            data.put("amountCents", entry.amountCents());
        }
        data.put("outcome", "SUCCESS");
        data.put("occurredAt", entry.at().toString());
        insert(id, AUDIT_TYPE, AUDIT_TOPIC, entry.entityId(), data, entry.at());
    }

    /** The data of each event as the AsyncAPI contract declares it. */
    private static Map<String, Object> data(DomainEvent event) {
        Map<String, Object> data = new LinkedHashMap<>();
        switch (event) {
            case DomainEvent.DailyAccrualSummary summary -> {
                data.put("businessDate", summary.businessDate().toString());
                data.put("runId", summary.runId().toString());
                data.put("productCode", summary.productCode());
                data.put("accruedCents", summary.accruedCents());
                data.put("accountsCount", summary.accountsCount());
                data.put("rateVersion", summary.rateVersion());
            }
            case DomainEvent.MemberInArrears arrears -> {
                data.put("memberId", arrears.memberId().toString());
                data.put("overdueDuesCount", arrears.overdueDuesCount());
                data.put("overdueAmountCents", arrears.overdueAmountCents());
                data.put("since", arrears.since().toString());
                // MS-01 reads these names
                data.put("arrearsCents", arrears.overdueAmountCents());
                data.put("sinceDate", arrears.since().toString());
                data.put("detectedAt", arrears.at().toString());
            }
            case DomainEvent.ArrearsCleared cleared -> {
                data.put("memberId", cleared.memberId().toString());
                data.put("clearedAt", cleared.clearedAt().toString());
            }
            case DomainEvent.PaymentReversalCompleted reversal -> {
                data.put("reversalId", reversal.reversalId().toString());
                data.put("transactionId", reversal.transactionId().toString());
                data.put("paymentId", reversal.paymentId().toString());
                data.put("outcome", reversal.completed() ? "COMPLETED" : "FAILED");
                if (reversal.errorCode() != null) {
                    data.put("errorCode", reversal.errorCode());
                }
                data.put("completedAt", reversal.completedAt().toString());
            }
        }
        return data;
    }

    private void insert(UUID id, String type, String topic, String key, Map<String, Object> data, Instant at) {
        jdbc.sql("""
                        INSERT INTO outbox (event_id, event_type, topic, event_key, payload, traceparent, occurred_at)
                        VALUES (:id, :type, :topic, :key, CAST(:payload AS jsonb), :traceparent, :occurredAt)
                        """)
                .param("id", id)
                .param("type", type)
                .param("topic", topic)
                .param("key", key)
                .param("payload", mapper.writeValueAsString(data))
                .param("traceparent", currentTraceparent(), Types.VARCHAR)
                .param("occurredAt", OffsetDateTime.ofInstant(at, ZoneOffset.UTC))
                .update();
    }

    private String currentTraceparent() {
        Tracer current = tracer.getIfAvailable();
        Span span = current == null ? null : current.currentSpan();
        return span == null
                ? null
                : TraceContext.format(span.context().traceId(), span.context().spanId());
    }
}
