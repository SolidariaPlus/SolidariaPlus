package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import java.math.BigDecimal;

/**
 * Evaluates prudential limits N-03 and N-04.
 *
 * <p>N-04: RESU_THRESHOLD cap — total deposits plus movement must not exceed the threshold.
 * N-03: Deposit cap — movement amount must not exceed 5% of total deposits.
 * Warning: When total deposits are below the activation floor, attach BELOW_DEPOSIT_CAP_FLOOR.
 *
 * <p>RF-03-04, RF-03-05: Returns typed rejection when breached.
 */
public class PrudentialLimitEvaluator {

    /**
     * Evaluates whether a movement amount respects prudential limits.
     *
     * @param params          the regulatory parameter set
     * @param totalDeposits   the current total deposits for the member/association
     * @param movementAmount  the amount of the proposed movement
     * @return the evaluation result
     */
    public PrudentialEvaluationResult evaluate(
            RegulatoryParameterSet params, MoneyCents totalDeposits, MoneyCents movementAmount) {
        MoneyCents projectedTotal = totalDeposits.add(movementAmount);

        // N-04: RESU threshold cap
        if (projectedTotal.compareTo(params.resuThreshold()) > 0) {
            return new PrudentialEvaluationResult.LimitBreachDetected(
                    "N-04",
                    "Projected total deposits " + projectedTotal.toMajorUnitsString() + " exceed RESU threshold "
                            + params.resuThreshold().toMajorUnitsString());
        }

        // N-03: Deposit cap (5% of total deposits)
        if (totalDeposits.cents() > 0
                && params.isDepositCapActive(totalDeposits)
                && params.depositCapPct().compareTo(BigDecimal.ZERO) > 0) {
            // capAmount = totalDeposits * depositCapPct / 100
            long capCents = Math.multiplyExact(
                            totalDeposits.cents(), params.depositCapPct().longValue())
                    / 100;
            MoneyCents capAmount = MoneyCents.of(capCents);
            if (movementAmount.compareTo(capAmount) > 0) {
                return new PrudentialEvaluationResult.LimitBreachDetected(
                        "N-03",
                        "Movement amount " + movementAmount.toMajorUnitsString()
                                + " exceeds deposit cap of "
                                + params.depositCapPct() + "% of total deposits");
            }
        }

        // Warning: below activation floor
        if (!params.depositCapFloor().isZero() && totalDeposits.compareTo(params.depositCapFloor()) < 0) {
            return new PrudentialEvaluationResult.BelowDepositCapFloor(
                    "Total deposits " + totalDeposits.toMajorUnitsString()
                            + " are below the activation floor "
                            + params.depositCapFloor().toMajorUnitsString());
        }

        return new PrudentialEvaluationResult.Ok();
    }

    /**
     * Checks a withdrawal against the N-03 cap only: it cannot raise the total, so N-04 never applies.
     */
    public PrudentialEvaluationResult evaluateWithdrawal(
            RegulatoryParameterSet params, MoneyCents totalDeposits, MoneyCents amount) {
        if (totalDeposits.cents() > 0
                && params.isDepositCapActive(totalDeposits)
                && params.depositCapPct().compareTo(BigDecimal.ZERO) > 0) {
            long capCents = Math.multiplyExact(
                            totalDeposits.cents(), params.depositCapPct().longValue())
                    / 100;
            if (amount.cents() > capCents) {
                return new PrudentialEvaluationResult.LimitBreachDetected(
                        "N-03",
                        "Withdrawal " + amount.toMajorUnitsString() + " exceeds deposit cap of "
                                + params.depositCapPct() + "% of total deposits");
            }
        }
        return new PrudentialEvaluationResult.Ok();
    }
}
