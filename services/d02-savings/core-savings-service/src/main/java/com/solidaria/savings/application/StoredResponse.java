package com.solidaria.savings.application;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Outcome of a command as it is kept in the idempotency record (ADR-023): a retry with the same key returns exactly
 * this response. {@code amountCents} lets a reused key with a different amount be detected.
 */
public record StoredResponse(String movementId, String accountId, String status, String message, long amountCents) {

    private static final Pattern STRING_FIELD = Pattern.compile("\"%s\":\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern AMOUNT_FIELD = Pattern.compile("\"amountCents\":(-?\\d+)");

    public String toJson() {
        return "{\"movementId\":\"" + escape(movementId) + "\",\"accountId\":\"" + escape(accountId)
                + "\",\"status\":\"" + escape(status) + "\",\"message\":\"" + escape(message)
                + "\",\"amountCents\":" + amountCents + "}";
    }

    public static Optional<StoredResponse> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        String movementId = field(json, "movementId");
        String accountId = field(json, "accountId");
        if (movementId == null && accountId == null) {
            return Optional.empty();
        }
        Matcher amount = AMOUNT_FIELD.matcher(json);
        return Optional.of(new StoredResponse(
                movementId,
                accountId,
                field(json, "status"),
                field(json, "message"),
                amount.find() ? Long.parseLong(amount.group(1)) : 0));
    }

    private static String field(String json, String name) {
        Matcher matcher =
                Pattern.compile(String.format(STRING_FIELD.pattern(), name)).matcher(json);
        return matcher.find() ? unescape(matcher.group(1)) : null;
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String unescape(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
