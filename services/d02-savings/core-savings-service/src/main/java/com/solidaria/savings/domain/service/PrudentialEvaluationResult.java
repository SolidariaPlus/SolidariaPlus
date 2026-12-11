package com.solidaria.savings.domain.service;

/**
 * Result of a prudential limit evaluation.
 * Sealed to ensure all outcomes are handled by callers.
 */
public sealed interface PrudentialEvaluationResult
        permits PrudentialEvaluationResult.Ok,
                PrudentialEvaluationResult.LimitBreachDetected,
                PrudentialEvaluationResult.BelowDepositCapFloor {

    record Ok() implements PrudentialEvaluationResult {}

    record LimitBreachDetected(String regulationCode, String message) implements PrudentialEvaluationResult {}

    record BelowDepositCapFloor(String message) implements PrudentialEvaluationResult {}
}
