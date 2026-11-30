package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;
import java.util.Objects;

public final class ContactChange {
    private final Instant changedAt;

    public ContactChange(Instant changedAt) {
        this.changedAt = Objects.requireNonNull(changedAt);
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
        ContactChange that = (ContactChange) o;
        return Objects.equals(changedAt, that.changedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(changedAt);
    }

    @Override
    public String toString() {
        return "ContactChange{changedAt=" + changedAt + '}';
    }
}
