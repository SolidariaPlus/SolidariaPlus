package com.solidaria.savings.application.port.output;

import com.solidaria.savings.application.StatementEntry;
import java.time.Instant;
import java.util.List;

/** Read side of the account statement (RF-03-08). */
public interface StatementQueryPort {

    /** Balance of the account just before {@code instant}: the opening balance of a statement period. */
    long balanceBefore(String accountId, Instant instant);

    /** Movements recorded in [{@code from}, {@code to}), ordered by time and sequence. */
    List<StatementEntry> findMovements(String accountId, Instant from, Instant to, int offset, int limit);
}
