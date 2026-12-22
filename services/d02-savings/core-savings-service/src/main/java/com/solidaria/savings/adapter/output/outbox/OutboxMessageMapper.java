package com.solidaria.savings.adapter.output.outbox;

import com.solidaria.savings.application.AccountOpenedDto;
import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.LimitBreachPreventedDto;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Maps an application outbox event to its Kafka topic, key and CloudEvent {@code data}. Field names follow
 * {@code contracts/asyncapi/core-savings.asyncapi.yaml}; the schemas forbid extra properties, so nothing else
 * (for example the member id of a movement) is written.
 */
final class OutboxMessageMapper {

    static final String SAVINGS_TOPIC = "core-savings.events";
    static final String AUDIT_TOPIC = "audit.records";

    private final JsonMapper mapper;

    OutboxMessageMapper(JsonMapper mapper) {
        this.mapper = mapper;
    }

    record Message(String topic, String key, String dataJson) {}

    Message map(OutboxEvent event) {
        ObjectNode data = mapper.createObjectNode();
        return switch (event) {
            case AccountOpenedDto e -> {
                data.put("accountRef", e.accountId());
                data.put("memberRef", e.memberId());
                data.put("currencyCode", e.currencyCode());
                data.put("openedAt", e.openedAt().toString());
                yield new Message(SAVINGS_TOPIC, e.accountId(), mapper.writeValueAsString(data));
            }
            case MovementRecordedDto e -> {
                data.put("movementRef", e.movementId());
                data.put("accountRef", e.accountId());
                data.put("amountMinorUnits", e.amount().cents());
                data.put("currencyCode", e.currencyCode());
                data.put("recordedAt", e.recordedAt().toString());
                yield new Message(SAVINGS_TOPIC, e.accountId(), mapper.writeValueAsString(data));
            }
            case LimitBreachPreventedDto e -> {
                data.put("accountRef", e.accountId());
                data.put("limitCode", e.limitCode());
                data.put("attemptedBalanceMinorUnits", e.attemptedBalanceCents());
                data.put("limitMinorUnits", e.limitCents());
                data.put("preventedAt", e.preventedAt().toString());
                yield new Message(SAVINGS_TOPIC, e.accountId(), mapper.writeValueAsString(data));
            }
            case AuditRecordDto e -> {
                data.put("actorRef", e.actorRef());
                data.put("actionCode", e.actionCode());
                data.put("entityRef", e.entityRef());
                data.put("occurredAt", e.occurredAt().toString());
                data.put("correlationId", e.correlationId());
                yield new Message(AUDIT_TOPIC, e.entityRef(), mapper.writeValueAsString(data));
            }
        };
    }

    /** CloudEvents {@code type} of each outbox event type, as declared in the AsyncAPI contract. */
    static String cloudEventType(String eventType) {
        return switch (eventType) {
            case "AccountOpened" -> "com.solidaria.savings.account-opened.v1";
            case "MovementRecorded" -> "com.solidaria.savings.movement-recorded.v1";
            case "LimitBreachPrevented" -> "com.solidaria.savings.limit-breach-prevented.v1";
            case "AuditRecord" -> "com.solidaria.audit.record.v1";
            default -> throw new IllegalArgumentException("Unknown outbox event type: " + eventType);
        };
    }
}
