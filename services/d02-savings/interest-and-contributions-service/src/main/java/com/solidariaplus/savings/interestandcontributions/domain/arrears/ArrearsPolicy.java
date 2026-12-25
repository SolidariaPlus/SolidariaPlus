package com.solidariaplus.savings.interestandcontributions.domain.arrears;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import java.time.LocalDate;
import java.util.List;

/** A due unpaid more than {@code graceDays} after its due date puts the member in arrears (RF-04-10). */
public record ArrearsPolicy(int graceDays) {

    public ArrearsPolicy {
        if (graceDays < 0) {
            throw new DomainException(DomainException.Code.VALIDATION_FAILED, "The grace period cannot be negative");
        }
    }

    public boolean isOverdue(Due due, LocalDate today) {
        return !due.isPaid() && today.isAfter(due.dueDate().plusDays(graceDays));
    }

    /** The change is reported only when the flag flips, so each fact is published once. */
    public ArrearsEvaluation evaluate(ArrearsStatus current, List<Due> memberDues, LocalDate today) {
        List<Due> overdue =
                memberDues.stream().filter(due -> isOverdue(due, today)).toList();
        if (overdue.isEmpty()) {
            return new ArrearsEvaluation(
                    ArrearsStatus.clear(current.memberId()),
                    current.inArrears() ? ArrearsEvaluation.Change.CLEARED : ArrearsEvaluation.Change.NONE);
        }
        MoneyCents amount = overdue.stream().map(Due::outstanding).reduce(MoneyCents.ZERO, MoneyCents::plus);
        LocalDate since = current.inArrears()
                ? current.since()
                : overdue.stream()
                        .map(Due::dueDate)
                        .min(LocalDate::compareTo)
                        .orElseThrow()
                        .plusDays(graceDays + 1L);
        return new ArrearsEvaluation(
                new ArrearsStatus(current.memberId(), overdue.size(), amount, since),
                current.inArrears() ? ArrearsEvaluation.Change.NONE : ArrearsEvaluation.Change.ENTERED);
    }
}
