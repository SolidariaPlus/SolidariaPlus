package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.Objects;

public final class CertificateNumber {
    private final int value;

    private CertificateNumber(int value) {
        if (value < 1) {
            throw new IllegalArgumentException("Certificate number must be positive");
        }
        this.value = value;
    }

    public static CertificateNumber of(int value) {
        return new CertificateNumber(value);
    }

    public int getValue() {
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
        CertificateNumber that = (CertificateNumber) o;
        return value == that.value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
