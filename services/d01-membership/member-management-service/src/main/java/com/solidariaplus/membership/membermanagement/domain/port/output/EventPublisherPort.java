package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.event.DomainEvent;

public interface EventPublisherPort {
    /** Records the event in the transactional outbox (ADR-001). */
    void publish(DomainEvent event);
}
