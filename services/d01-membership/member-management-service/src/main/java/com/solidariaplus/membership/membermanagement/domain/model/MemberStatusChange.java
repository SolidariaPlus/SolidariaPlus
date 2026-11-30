package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;

public final class MemberStatusChange {
    private final MemberStatus status;
    private final String reason;
    private final Instant changedAt;

    public MemberStatusChange(MemberStatus status, String reason, Instant changedAt) {
        this.status = Objects.requireNonNull(status);
        this.reason = Objects.requireNonNull(reason);
        this.changedAt = Objects.requireNonNull(changedAt);
    }

    public MemberStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberStatusChange that = (MemberStatusChange) o;
        return status == that.status
                && Objects.equals(reason, that.reason)
                && Objects.equals(changedAt, that.changedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, reason, changedAt);
    }

    @Override
    public String toString() {
        return "MemberStatusChange{status=" + status + ", reason='" + reason + "', changedAt=" + changedAt + '}';
    }
}
