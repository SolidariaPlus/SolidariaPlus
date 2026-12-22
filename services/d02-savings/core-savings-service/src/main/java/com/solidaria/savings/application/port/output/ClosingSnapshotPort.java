package com.solidaria.savings.application.port.output;

import com.solidaria.savings.application.ClosingSnapshotView;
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

    /** Latest snapshot of the account on or before the date. */
    java.util.Optional<ClosingSnapshotView> findLatestOnOrBefore(String accountId, LocalDate date);
}
