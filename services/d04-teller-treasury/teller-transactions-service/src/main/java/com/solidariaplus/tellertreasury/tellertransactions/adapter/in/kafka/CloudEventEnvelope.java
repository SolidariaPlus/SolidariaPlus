package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.kafka;

import java.time.Instant;
import java.time.LocalDate;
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

    /** Null when absent. */
    String optionalText(String field) {
        return text(data, field);
    }

    UUID requiredUuid(String field) {
        return UUID.fromString(requiredText(field));
    }

    Instant requiredInstant(String field) {
        try {
            return OffsetDateTime.parse(requiredText(field)).toInstant();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a date-time: " + field, e);
        }
    }

    LocalDate requiredDate(String field) {
        try {
            return LocalDate.parse(requiredText(field));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a date: " + field, e);
        }
    }

    long requiredLong(String field) {
        JsonNode node = data.path(field);
        if (!node.isIntegralNumber()) {
            throw new IllegalArgumentException("The event data lacks the integer " + field);
        }
        return node.asLong();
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
