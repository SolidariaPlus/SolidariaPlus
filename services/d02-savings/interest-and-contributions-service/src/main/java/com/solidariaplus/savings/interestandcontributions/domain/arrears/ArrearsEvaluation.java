package com.solidariaplus.savings.interestandcontributions.domain.arrears;

/** New status of a member and the change that has to be published, if any. */
public record ArrearsEvaluation(ArrearsStatus status, Change change) {

    public enum Change {
        NONE,
        ENTERED,
        CLEARED
    }
}
