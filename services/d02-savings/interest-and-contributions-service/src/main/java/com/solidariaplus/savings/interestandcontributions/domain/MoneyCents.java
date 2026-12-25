package com.solidariaplus.savings.interestandcontributions.domain;

/** A non-negative amount in integer cents (RN-02-10). */
public record MoneyCents(long cents) implements Comparable<MoneyCents> {

    public static final MoneyCents ZERO = new MoneyCents(0);

    public MoneyCents {
        if (cents < 0) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, "An amount cannot be negative");
        }
    }

    public static MoneyCents of(long cents) {
        return new MoneyCents(cents);
    }

    public MoneyCents plus(MoneyCents other) {
        return new MoneyCents(Math.addExact(cents, other.cents));
    }

    public MoneyCents minus(MoneyCents other) {
        return new MoneyCents(Math.subtractExact(cents, other.cents));
    }

    public MoneyCents min(MoneyCents other) {
        return cents <= other.cents ? this : other;
    }

    public boolean isZero() {
        return cents == 0;
    }

    @Override
    public int compareTo(MoneyCents other) {
        return Long.compare(cents, other.cents);
    }
}
