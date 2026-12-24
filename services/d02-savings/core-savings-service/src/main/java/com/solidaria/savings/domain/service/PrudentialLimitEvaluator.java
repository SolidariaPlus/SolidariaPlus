package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.RegulatoryParameterSet;
import java.util.Optional;

/** Prudential limits of a credit: N-04 (RESU threshold) and N-03 (share of the total deposits). RF-03-04, RF-03-05. */
public class PrudentialLimitEvaluator {

    public enum Limit {
        RESU_THRESHOLD,
        DEPOSIT_CAP
    }

    /** A limit that the credit would break. */
    public record LimitBreachDetected(Limit limit, long attemptedBalanceCents, long limitCents) {}

    /** {@code belowDepositCapFloor} warns that N-03 is not enforced yet because the deposits are too small. */
    public record Evaluation(Optional<LimitBreachDetected> breach, boolean belowDepositCapFloor) {}

    public Evaluation evaluateCredit(
            long balanceCents, long creditCents, long totalDepositsCents, RegulatoryParameterSet parameters) {
        long newBalance = Math.addExact(balanceCents, creditCents);
        if (newBalance > parameters.resuThresholdCents()) {
            return new Evaluation(
                    Optional.of(
                            new LimitBreachDetected(Limit.RESU_THRESHOLD, newBalance, parameters.resuThresholdCents())),
                    false);
        }
        long totalAfter = Math.addExact(totalDepositsCents, creditCents);
        if (totalAfter < parameters.depositCapFloorCents()) {
            return new Evaluation(Optional.empty(), true);
        }
        long cap = Math.multiplyExact(totalAfter, (long) parameters.depositCapPercent()) / 100;
        if (newBalance > cap) {
            return new Evaluation(Optional.of(new LimitBreachDetected(Limit.DEPOSIT_CAP, newBalance, cap)), false);
        }
        return new Evaluation(Optional.empty(), false);
    }
}
