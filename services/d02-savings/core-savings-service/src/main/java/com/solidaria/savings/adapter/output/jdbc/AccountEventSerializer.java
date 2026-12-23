package com.solidaria.savings.adapter.output.jdbc;

import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import java.time.Instant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Converts domain events to the JSON stored in {@code savings_account_events.payload_json} and back.
 * Jackson escapes every value; the field names are the ones of the payload of each event.
 */
final class AccountEventSerializer {

    private final JsonMapper mapper;

    AccountEventSerializer(JsonMapper mapper) {
        this.mapper = mapper;
    }

    String toJson(DomainEvent event) {
        ObjectNode node = mapper.createObjectNode();
        node.put("accountId", event.accountId());
        switch (event) {
            case AccountOpenedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("opening_balance_cents", e.openingBalance().cents());
                node.put("currencyCode", e.currencyCode());
                node.put("openedAt", e.openedAt().toString());
                node.put("status", e.status().name());
            }
            case AccountCreditedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("amount_cents", e.amount().cents());
                node.put("currencyCode", e.currencyCode());
                node.put("descriptionCode", e.descriptionCode());
                node.put("idempotencyKey", e.idempotencyKey());
                node.put("occurredAt", e.recordedAt().toString());
            }
            case AccountDebitedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("amount_cents", e.amount().cents());
                node.put("currencyCode", e.currencyCode());
                node.put("descriptionCode", e.descriptionCode());
                node.put("idempotencyKey", e.idempotencyKey());
                node.put("occurredAt", e.recordedAt().toString());
            }
            case HoldPlacedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("holdId", e.holdId());
                node.put("holdType", e.type().name());
                node.put("amount_cents", e.amount().cents());
                node.put(
                        "expires_at",
                        e.expiresAt() == null ? null : e.expiresAt().toString());
                node.put("reasonCode", e.reasonCode());
                node.put("idempotencyKey", e.idempotencyKey());
                node.put("placed_at", e.placedAt().toString());
            }
            case HoldReleasedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("holdId", e.holdId());
                node.put("amount_cents", e.amount().cents());
                node.put("released_at", e.releasedAt().toString());
            }
            case InterestCreditedEvent e -> {
                node.put("memberId", e.memberId());
                node.put("interest_cents", e.interestAmount().cents());
                node.put("currencyCode", e.currencyCode());
                node.put("credited_at", e.creditedAt().toString());
            }
        }
        return mapper.writeValueAsString(node);
    }

    DomainEvent fromJson(String eventType, String json) {
        JsonNode n = mapper.readTree(json);
        String accountId = n.path("accountId").asString();
        String memberId = n.path("memberId").asString();
        return switch (eventType) {
            case "AccountOpened" ->
                new AccountOpenedEvent(
                        accountId,
                        memberId,
                        MoneyCents.of(n.path("opening_balance_cents").asLong()),
                        n.path("currencyCode").asString(),
                        instant(n, "openedAt"),
                        AccountStatus.valueOf(n.path("status").asString()));
            case "AccountCredited" ->
                new AccountCreditedEvent(
                        accountId,
                        memberId,
                        MoneyCents.of(n.path("amount_cents").asLong()),
                        n.path("currencyCode").asString(),
                        text(n, "descriptionCode"),
                        n.path("idempotencyKey").asString(),
                        instant(n, "occurredAt"));
            case "AccountDebited" ->
                new AccountDebitedEvent(
                        accountId,
                        memberId,
                        MoneyCents.of(n.path("amount_cents").asLong()),
                        n.path("currencyCode").asString(),
                        text(n, "descriptionCode"),
                        n.path("idempotencyKey").asString(),
                        instant(n, "occurredAt"));
            case "HoldPlaced" ->
                new HoldPlacedEvent(
                        accountId,
                        memberId,
                        n.path("holdId").asString(),
                        HoldType.valueOf(n.path("holdType").asString()),
                        MoneyCents.of(n.path("amount_cents").asLong()),
                        instant(n, "expires_at"),
                        text(n, "reasonCode"),
                        n.path("idempotencyKey").asString(),
                        instant(n, "placed_at"));
            case "HoldReleased" ->
                new HoldReleasedEvent(
                        accountId,
                        memberId,
                        n.path("holdId").asString(),
                        MoneyCents.of(n.path("amount_cents").asLong()),
                        instant(n, "released_at"));
            case "InterestCredited" ->
                new InterestCreditedEvent(
                        accountId,
                        memberId,
                        MoneyCents.of(n.path("interest_cents").asLong()),
                        n.path("currencyCode").asString(),
                        instant(n, "credited_at"));
            default -> throw new IllegalStateException("Unknown event type in the event store: " + eventType);
        };
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : Instant.parse(value);
    }
}
