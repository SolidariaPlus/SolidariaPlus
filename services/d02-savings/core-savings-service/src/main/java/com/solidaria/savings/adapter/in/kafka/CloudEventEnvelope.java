package com.solidaria.savings.adapter.in.kafka;

import java.time.Instant;
import java.util.Locale;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A CloudEvents 1.0 structured-JSON message as the other services publish it (AsyncAPI contract). A message that is
 * not valid JSON, or lacks a required attribute, throws {@link IllegalArgumentException}: it can never succeed, so the
 * consumers send it to the dead-letter topic instead of retrying it.
 */
record CloudEventEnvelope(String id, String type, JsonNode data) {

    static CloudEventEnvelope parse(JsonMapper mapper, String json) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The message is not valid JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("The message is not a JSON object");
        }
        CloudEventEnvelope envelope = new CloudEventEnvelope(
                text(root, "id"), text(root, "type"), root.path("data").isObject() ? root.path("data") : null);
        if (envelope.data == null) {
            throw new IllegalArgumentException("The event has no data");
        }
        return envelope;
    }

    /**
     * Name of the event without its prefix, version and spelling, so that {@code
     * ec.solidariaplus.membership.EligibilityChanged.v1} (the platform naming) and {@code
     * ...eligibility-changed.v1} are the same event: {@code eligibilitychanged}.
     */
    String name() {
        if (type == null) {
            return "";
        }
        String[] parts = type.split("\\.");
        String name = parts.length >= 2 ? parts[parts.length - 2] : type;
        return name.replace("-", "").toLowerCase(Locale.ROOT);
    }

    /** Required string of {@code data}. */
    String requiredText(String field) {
        String value = text(data, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("The event data lacks '" + field + "'");
        }
        return value;
    }

    /** First of the given fields that is present: the producers name the same thing differently across contracts. */
    String requiredTextAny(String... fields) {
        for (String field : fields) {
            String value = text(data, field);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        throw new IllegalArgumentException("The event data lacks any of " + String.join(", ", fields));
    }

    Instant requiredInstantAny(String... fields) {
        return parseInstant(requiredTextAny(fields));
    }

    /** Optional date-time of {@code data}; null when absent. */
    Instant optionalInstant(String field) {
        String value = text(data, field);
        return value == null || value.isBlank() ? null : parseInstant(value);
    }

    /** Optional string of {@code data}; null when absent. */
    String optionalText(String field) {
        String value = text(data, field);
        return value == null || value.isBlank() ? null : value;
    }

    boolean requiredBoolean(String field) {
        JsonNode node = data.path(field);
        if (!node.isBoolean()) {
            throw new IllegalArgumentException("The event data lacks the boolean '" + field + "'");
        }
        return node.asBoolean();
    }

    int requiredInt(String field) {
        JsonNode node = data.path(field);
        if (!node.isIntegralNumber()) {
            throw new IllegalArgumentException("The event data lacks the integer '" + field + "'");
        }
        return node.asInt();
    }

    Instant requiredInstant(String field) {
        return parseInstant(requiredText(field));
    }

    private static Instant parseInstant(String value) {
        try {
            return Instant.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("The event date-time '" + value + "' is not valid", e);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.asString() : null;
    }
}
