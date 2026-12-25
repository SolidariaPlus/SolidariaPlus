package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.dues.ContributionPayment;
import com.solidariaplus.savings.interestandcontributions.domain.dues.DueSettlement;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Collections and their allocation to dues. */
public interface PaymentPort {

    /** False when the payment was already registered. */
    boolean saveIfAbsent(ContributionPayment payment);

    Optional<ContributionPayment> findById(UUID paymentId);

    void saveAllocations(List<DueSettlement> allocations);

    List<DueSettlement> findAllocations(UUID paymentId);

    void markReversed(List<DueSettlement> allocations);
}
