package com.solidaria.savings.application.port.output;

import com.solidaria.savings.application.ClosingSnapshotView;
import com.solidaria.savings.application.MemberClosingSnapshotView;
import java.time.LocalDate;
import java.util.List;

/** Daily closing balances. One snapshot per account and business date; the first one written wins. */
public interface ClosingSnapshotPort {

    /** Stores the snapshot; returns {@code false} when the account already has one for that date. */
    boolean save(ClosingSnapshotView snapshot);

    /**
     * Snapshots of an account with {@code from <= businessDate <= to} and {@code businessDate > after} (cursor, may be
     * null), ordered by date ascending.
     */
    List<ClosingSnapshotView> find(String accountId, LocalDate from, LocalDate to, LocalDate after, int limit);

    /** Snapshots of a date with their owner, ordered by account id, after the cursor (may be null). */
    List<MemberClosingSnapshotView> findByDate(LocalDate date, String afterAccountId, int limit);

    /** True when an account opened up to {@code openedUntil} has no snapshot for the date. */
    boolean hasMissing(LocalDate date, java.time.Instant openedUntil);

    /** Latest snapshot of the account on or before the date. */
    java.util.Optional<ClosingSnapshotView> findLatestOnOrBefore(String accountId, LocalDate date);
}
