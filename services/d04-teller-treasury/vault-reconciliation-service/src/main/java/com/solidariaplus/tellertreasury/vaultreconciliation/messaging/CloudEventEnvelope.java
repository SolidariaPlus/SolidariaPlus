package com.solidariaplus.tellertreasury.vaultreconciliation.messaging;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A CloudEvents 1.0 structured JSON message. An invalid one throws {@link IllegalArgumentException}, which
 * sends it to the dead-letter topic without retries.
 */
record CloudEventEnvelope(UUID id, String type, JsonNode data) {

    static CloudEventEnvelope parse(JsonMapper mapper, String json) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The message is not valid JSON", e);
        }
        if (root == null || !root.isObject() || !"1.0".equals(text(root, "specversion"))) {
            throw new IllegalArgumentException("The message is not a CloudEvents 1.0 event");
        }
        require(root, "source");
        if (!root.path("data").isObject()) {
            throw new IllegalArgumentException("The event has no data");
        }
        return new CloudEventEnvelope(UUID.fromString(require(root, "id")), require(root, "type"), root.path("data"));
    }

    String requiredText(String field) {
        return require(data, field);
    }

    UUID requiredUuid(String field) {
        return UUID.fromString(requiredText(field));
    }

    long requiredCents(String field) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || value.asLong() < 0) {
            throw new IllegalArgumentException("Not an amount in cents: " + field);
        }
        return value.asLong();
    }

    Instant requiredInstant(String field) {
        try {
            return OffsetDateTime.parse(requiredText(field)).toInstant();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a date-time: " + field, e);
        }
    }

    private static String require(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("The event lacks " + field);
        }
        return value;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.asString() : null;
    }
}
