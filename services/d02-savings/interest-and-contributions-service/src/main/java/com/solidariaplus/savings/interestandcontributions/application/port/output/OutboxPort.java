package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import java.util.List;

/** Events stored in the transaction of the change that caused them. */
public interface OutboxPort {

    void publish(List<DomainEvent> events);
}
