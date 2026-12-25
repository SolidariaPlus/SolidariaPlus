package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ArrearsStatusPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsEvaluation;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsPolicy;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Re-evaluates a member and publishes the flag only when it flips; call inside a transaction. */
public final class ArrearsUpdater {

    private final DuePort dues;
    private final ArrearsStatusPort statuses;
    private final OutboxPort outbox;
    private final ArrearsPolicy policy;
    private final Clock clock;

    public ArrearsUpdater(
            DuePort dues, ArrearsStatusPort statuses, OutboxPort outbox, ContributionsSettings settings, Clock clock) {
        this.dues = dues;
        this.statuses = statuses;
        this.outbox = outbox;
        this.policy = new ArrearsPolicy(settings.arrearsGraceDays());
        this.clock = clock;
    }

    ArrearsEvaluation.Change update(UUID memberId) {
        Instant now = clock.instant();
        ArrearsStatus current = statuses.find(memberId).orElseGet(() -> ArrearsStatus.clear(memberId));
        ArrearsEvaluation evaluation =
                policy.evaluate(current, dues.findByMemberForUpdate(memberId), BusinessCalendar.dateOf(now));
        ArrearsStatus status = evaluation.status();
        if (!status.equals(current)) {
            statuses.save(status);
        }
        if (evaluation.change() == ArrearsEvaluation.Change.ENTERED) {
            outbox.publish(List.of(new DomainEvent.MemberInArrears(
                    memberId, status.overdueDuesCount(), status.overdueAmount().cents(), status.since(), now)));
        } else if (evaluation.change() == ArrearsEvaluation.Change.CLEARED) {
            outbox.publish(List.of(new DomainEvent.ArrearsCleared(memberId, now)));
        }
        return evaluation.change();
    }
}
