package com.solidariaplus.tellertreasury.tellertransactions.domain;

public record MoneyCents(long value) {

    public static final MoneyCents ZERO = new MoneyCents(0);

    public MoneyCents {
        if (value < 0) {
            throw DomainException.invalid("An amount cannot be negative");
        }
    }

    public MoneyCents plus(MoneyCents other) {
        return new MoneyCents(Math.addExact(value, other.value));
    }

    public MoneyCents minus(MoneyCents other) {
        return new MoneyCents(value - other.value);
    }

    public boolean isGreaterThan(MoneyCents other) {
        return value > other.value;
    }
}
