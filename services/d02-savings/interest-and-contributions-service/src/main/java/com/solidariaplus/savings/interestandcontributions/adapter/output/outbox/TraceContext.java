package com.solidariaplus.savings.interestandcontributions.adapter.output.outbox;

import java.util.concurrent.ThreadLocalRandom;

/** W3C {@code traceparent}: {@code 00-<trace-id>-<parent-id>-<flags>}. */
final class TraceContext {

    private TraceContext() {}

    static String format(String traceId, String spanId) {
        return "00-" + leftPad(traceId, 32) + "-" + leftPad(spanId, 16) + "-01";
    }

    /** For rows stored outside any trace. */
    static String generate() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return format(hex(random.nextLong() | 1L) + hex(random.nextLong()), hex(random.nextLong() | 1L));
    }

    private static String hex(long value) {
        return String.format("%016x", value);
    }

    private static String leftPad(String value, int length) {
        return value.length() >= length ? value : "0".repeat(length - value.length()) + value;
    }
}
