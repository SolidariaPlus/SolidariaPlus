package com.solidaria.savings.application.port.out;

import com.solidaria.savings.domain.event.DomainEvent;
import java.util.List;

public interface AccountEventStorePort {

    void append(List<DomainEvent> events);

    List<DomainEvent> loadEvents(String accountId);
}
