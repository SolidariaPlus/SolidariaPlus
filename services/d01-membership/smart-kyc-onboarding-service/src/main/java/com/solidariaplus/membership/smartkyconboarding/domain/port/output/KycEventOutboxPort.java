package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;

public interface KycEventOutboxPort {
    void append(DomainEvent event);
}
