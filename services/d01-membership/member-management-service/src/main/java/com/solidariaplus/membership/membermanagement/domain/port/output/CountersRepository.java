package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.CounterName;

public interface CountersRepository {
    long nextValue(CounterName name);
}
