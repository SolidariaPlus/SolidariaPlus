package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A CloudEvents 1.0 structured JSON message. An invalid one throws {@link IllegalArgumentException}, which sends it to
 * the dead-letter topic without retries.
 */
record CloudEventEnvelope(String id, String type, String time, JsonNode data) {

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
        return new CloudEventEnvelope(
                require(root, "id"), require(root, "type"), text(root, "time"), root.path("data"));
    }

    /** First present field: producers name the same thing differently across contracts. */
    String requiredText(String... fields) {
        for (String field : fields) {
            String value = text(data, field);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        throw new IllegalArgumentException("The event data lacks " + String.join(" or ", fields));
    }

    UUID requiredUuid(String... fields) {
        return UUID.fromString(requiredText(fields));
    }

    Instant requiredInstant(String field) {
        return instant(requiredText(field));
    }

    Instant requiredTime() {
        if (time == null) {
            throw new IllegalArgumentException("The event lacks its time");
        }
        return instant(time);
    }

    long requiredPositiveLong(String field) {
        JsonNode node = data.path(field);
        if (!node.isIntegralNumber() || node.asLong() < 1) {
            throw new IllegalArgumentException("The event data lacks the positive integer " + field);
        }
        return node.asLong();
    }

    private static Instant instant(String value) {
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not a date-time: " + value, e);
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
