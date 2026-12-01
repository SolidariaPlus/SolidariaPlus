package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.CounterName;

public interface CountersRepository {
    /** Next gap-free number; the counter row stays locked until the transaction ends (ADR-007). */
    long nextValue(CounterName name);
}
