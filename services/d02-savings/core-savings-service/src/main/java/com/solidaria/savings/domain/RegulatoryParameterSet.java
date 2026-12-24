package com.solidaria.savings.domain;

/** Versioned regulatory limits (RES-02-01, ADR-066). Amounts are in cents. */
public record RegulatoryParameterSet(
        int version, long resuThresholdCents, int depositCapPercent, long depositCapFloorCents, long minBalanceCents) {

    public RegulatoryParameterSet {
        if (resuThresholdCents <= 0 || depositCapFloorCents < 0 || minBalanceCents < 0) {
            throw new IllegalArgumentException("Invalid regulatory amounts");
        }
        if (depositCapPercent <= 0 || depositCapPercent > 100) {
            throw new IllegalArgumentException("depositCapPercent must be in 1..100");
        }
    }
}
