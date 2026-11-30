package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.Objects;
import java.util.UUID;

public final class MemberId {
    private final UUID value;

    private MemberId(UUID value) {
        this.value = Objects.requireNonNull(value, "MemberId cannot be null");
    }

    public static MemberId of(UUID value) {
        return new MemberId(value);
    }

    public static MemberId random() {
        return new MemberId(UUID.randomUUID());
    }

    public static MemberId fromString(String value) {
        return new MemberId(UUID.fromString(value));
    }

    public UUID getValue() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberId memberId = (MemberId) o;
        return Objects.equals(value, memberId.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
