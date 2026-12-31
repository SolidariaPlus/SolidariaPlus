package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Cash counted by denomination of the US dollar, in cents. */
public record CashCount(List<Line> lines) {

    private static final Set<Long> DENOMINATIONS =
            Set.of(1L, 5L, 10L, 25L, 50L, 100L, 500L, 1_000L, 2_000L, 5_000L, 10_000L);
    private static final int MAX_QUANTITY = 100_000;

    public record Line(long valueCents, int quantity) {}

    public static CashCount of(List<Line> lines) {
        Set<Long> seen = new HashSet<>();
        for (Line line : lines) {
            if (!DENOMINATIONS.contains(line.valueCents())
                    || !seen.add(line.valueCents())
                    || line.quantity() < 0
                    || line.quantity() > MAX_QUANTITY) {
                throw new BusinessRuleException(BusinessRuleException.Code.INVALID_COUNT, "Invalid cash count");
            }
        }
        return new CashCount(List.copyOf(lines));
    }

    public long total() {
        return lines.stream()
                .mapToLong(line -> line.valueCents() * line.quantity())
                .sum();
    }
}
