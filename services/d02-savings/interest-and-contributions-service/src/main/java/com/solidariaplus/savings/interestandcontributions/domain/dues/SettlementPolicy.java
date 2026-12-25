package com.solidariaplus.savings.interestandcontributions.domain.dues;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Allocation of collections to dues, oldest first, and its reversal (RF-04-08, RF-04-09). */
public final class SettlementPolicy {

    public static final Comparator<Due> OLDEST_FIRST =
            Comparator.comparing(Due::dueDate).thenComparing(Due::period).thenComparing(Due::dueId);

    private SettlementPolicy() {}

    public static Settlement settle(UUID paymentId, MoneyCents payment, List<Due> memberDues) {
        List<Due> changed = new ArrayList<>();
        List<DueSettlement> allocations = new ArrayList<>();
        MoneyCents remaining = payment;
        for (Due due : memberDues.stream().sorted(OLDEST_FIRST).toList()) {
            if (remaining.isZero()) {
                break;
            }
            if (due.isPaid()) {
                continue;
            }
            MoneyCents applied = remaining.min(due.outstanding());
            changed.add(due.pay(applied));
            allocations.add(new DueSettlement(paymentId, due.dueId(), applied, null));
            remaining = remaining.minus(applied);
        }
        return new Settlement(changed, allocations, remaining);
    }

    /** Allocations already reversed are left alone, so a repeated reversal changes nothing. */
    public static Settlement reverse(List<DueSettlement> allocations, List<Due> dues, Instant at) {
        Map<UUID, Due> byId = dues.stream().collect(Collectors.toMap(Due::dueId, Function.identity()));
        List<Due> changed = new ArrayList<>();
        List<DueSettlement> reversed = new ArrayList<>();
        for (DueSettlement allocation : allocations) {
            if (allocation.isReversed()) {
                continue;
            }
            Due due = byId.get(allocation.dueId());
            if (due == null) {
                throw new DomainException(DomainException.Code.VALIDATION_FAILED, "A settled due is missing");
            }
            changed.add(due.restore(allocation.amount()));
            reversed.add(allocation.reversed(at));
        }
        return new Settlement(changed, reversed, MoneyCents.ZERO);
    }
}
