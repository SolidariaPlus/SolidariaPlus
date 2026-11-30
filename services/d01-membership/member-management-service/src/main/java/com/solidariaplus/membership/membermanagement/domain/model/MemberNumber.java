package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

public final class MemberNumber {
    private static final Pattern PATTERN = Pattern.compile("^[0-9]{1,10}$");
    private final String value;

    private MemberNumber(String value) {
        Objects.requireNonNull(value, "MemberNumber cannot be null");
        if (!PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid member number format: " + value);
        }
        this.value = value;
    }

    public static MemberNumber of(String value) {
        return new MemberNumber(value);
    }

    public String getValue() {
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
        MemberNumber that = (MemberNumber) o;
        return Objects.equals(value, that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
