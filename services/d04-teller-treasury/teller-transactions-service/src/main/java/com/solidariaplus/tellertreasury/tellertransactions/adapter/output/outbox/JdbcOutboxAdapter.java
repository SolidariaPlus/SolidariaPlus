package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.outbox;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.AuditPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.event.DomainEvent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Events and audit records are stored in the transaction of the change (ADR-045). The events with an audience are also
 * the push notifications: the dispatcher of A1 reads them from Kafka (SAD §4.5).
 */
@Repository
@OutboundAdapter
public class JdbcOutboxAdapter implements OutboxPort, AuditPort {

    private static final String EVENTS_TOPIC = "teller-transactions.events";
    private static final String AUDIT_TOPIC = "audit.records";
    private static final String CASH = "ec.solidariaplus.cash.";
    private static final String AUDIT_TYPE = "ec.solidariaplus.compliance.AuditRecord.v1";
    private static final String BOARD = "BOARD";

    private final OutboxWriter outbox;
    private final Clock clock;

    public JdbcOutboxAdapter(OutboxWriter outbox, Clock clock) {
        this.outbox = outbox;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void publish(List<DomainEvent> events) {
        Instant now = clock.instant();
        events.forEach(event -> outbox.write(
                UUID.randomUUID(),
                new OutboxWriter.Message(EVENTS_TOPIC, event.key(), CASH + event.name() + ".v1", data(event)),
                now));
    }

    @Override
    @Transactional
    public void record(AuditPort.Entry entry) {
        UUID id = UUID.randomUUID();
        String member = entry.memberId().value().toString();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("recordId", id.toString());
        data.put("recordType", "ACTION");
        data.put("action", entry.action());
        data.put("actorSub", entry.actor());
        data.put("actorRole", entry.actorRole());
        data.put("entityType", "MEMBER");
        data.put("entityId", member);
        data.put("outcome", entry.outcome());
        data.put("occurredAt", entry.at().toString());
        outbox.write(id, new OutboxWriter.Message(AUDIT_TOPIC, member, AUDIT_TYPE, data), entry.at());
    }

    /** The data of each event as the AsyncAPI contract declares it. */
    private static Map<String, Object> data(DomainEvent event) {
        Map<String, Object> data = new LinkedHashMap<>();
        switch (event) {
            case DomainEvent.CashTransactionRecorded recorded -> cash(data, recorded.transaction());
            case DomainEvent.ContributionPaymentReceived paid -> {
                payment(
                        data,
                        paid.item(),
                        paid.transactionId().value(),
                        paid.memberId().value());
                data.put("contributionType", contributionType(paid.item()));
                received(data, paid.businessDate().toString(), paid.occurredAt());
            }
            case DomainEvent.LoanPaymentReceived paid -> {
                payment(
                        data,
                        paid.item(),
                        paid.transactionId().value(),
                        paid.memberId().value());
                data.put("loanId", paid.item().loanId().toString());
                data.put("paymentMode", "CASH");
                received(data, paid.businessDate().toString(), paid.occurredAt());
            }
            case DomainEvent.ContributionPaymentReversed reversed -> {
                payment(
                        data,
                        reversed.item(),
                        reversed.transactionId().value(),
                        reversed.memberId().value());
                data.put("reversalId", reversed.reversalId().value().toString());
                reversed(data, reversed.occurredAt());
            }
            case DomainEvent.LoanPaymentReversed reversed -> {
                payment(
                        data,
                        reversed.item(),
                        reversed.transactionId().value(),
                        reversed.memberId().value());
                data.put("reversalId", reversed.reversalId().value().toString());
                data.put("loanId", reversed.item().loanId().toString());
                reversed(data, reversed.occurredAt());
            }
            case DomainEvent.ReversalCompleted completed -> {
                data.put("reversalId", completed.reversalId().value().toString());
                data.put("transactionId", completed.transactionId().value().toString());
                data.put("completedAt", completed.completedAt().toString());
                data.put(
                        "audience",
                        Map.of(
                                "roles",
                                List.of(BOARD),
                                "subjects",
                                List.of(completed.requestedBy().value())));
            }
            case DomainEvent.ReversalFailed failed -> {
                data.put("reversalId", failed.reversalId().value().toString());
                data.put("transactionId", failed.transactionId().value().toString());
                data.put("failedStep", failed.failedStep().name());
                data.put("errorCode", failed.errorCode() == null ? "UNSPECIFIED" : failed.errorCode());
                data.put("failedAt", failed.failedAt().toString());
                data.put(
                        "audience",
                        Map.of(
                                "roles",
                                List.of(BOARD),
                                "subjects",
                                List.of(failed.requestedBy().value())));
            }
            case DomainEvent.AuthorizationRequested requested -> authorization(data, requested);
        }
        return data;
    }

    private static void cash(Map<String, Object> data, Transaction transaction) {
        var origin = transaction.origin();
        data.put("transactionId", transaction.id().value().toString());
        data.put("folio", transaction.folio().orElseThrow().toString());
        data.put("kind", transaction.kind().name());
        transaction
                .reverses()
                .ifPresent(id -> data.put("reversesTransactionId", id.value().toString()));
        data.put("sessionId", origin.sessionId().value().toString());
        data.put("stationId", origin.stationId());
        data.put("tellerSub", origin.teller().value());
        data.put("memberId", origin.memberId().value().toString());
        data.put("direction", transaction.direction().name());
        data.put("totalCents", transaction.total().value());
        data.put(
                "items",
                transaction.items().items().stream()
                        .map(JdbcOutboxAdapter::item)
                        .toList());
        data.put("businessDate", origin.businessDate().toString());
        data.put("recordedAt", transaction.completedAt().orElseThrow().toString());
    }

    private static Map<String, Object> item(TransactionItem item) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("itemId", item.itemId().toString());
        data.put("purpose", item.purpose().name());
        data.put("amountCents", item.amount().value());
        if (item.loanId() != null) {
            data.put("loanId", item.loanId().toString());
        }
        return data;
    }

    private static void payment(Map<String, Object> data, TransactionItem item, UUID transaction, UUID member) {
        data.put("paymentId", item.itemId().toString());
        data.put("transactionId", transaction.toString());
        data.put("memberId", member.toString());
        data.put("amountCents", item.amount().value());
    }

    /** MS-04 reads occurredAt, the same instant as receivedAt and reversedAt. */
    private static void received(Map<String, Object> data, String businessDate, Instant at) {
        data.put("businessDate", businessDate);
        data.put("receivedAt", at.toString());
        data.put("occurredAt", at.toString());
    }

    private static void reversed(Map<String, Object> data, Instant at) {
        data.put("reversedAt", at.toString());
        data.put("occurredAt", at.toString());
    }

    private static String contributionType(TransactionItem item) {
        return item.purpose() == Purpose.ORDINARY_CONTRIBUTION ? "ORDINARY" : "EXTRAORDINARY";
    }

    private static void authorization(Map<String, Object> data, DomainEvent.AuthorizationRequested requested) {
        Reversal reversal = requested.reversal();
        String id = reversal.id().value().toString();
        String requester = requested.requestedBy().value();
        data.put("authorizationRequestId", id);
        data.put("subjectType", "TELLER_REVERSAL");
        data.put("subjectId", id);
        data.put("requestedBy", requester);
        data.put("amountCents", requested.amountCents());
        data.put("requestedAt", reversal.requestedAt().toString());
        data.put("audience", Map.of("roles", List.of(BOARD), "excludeSubjects", List.of(requester)));
    }
}
