package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.event.DomainEvent;

/**
 * Output port for publishing domain events (outbox / messaging).
 */
public interface EventPublisherPort {

    void publish(DomainEvent event);
}
