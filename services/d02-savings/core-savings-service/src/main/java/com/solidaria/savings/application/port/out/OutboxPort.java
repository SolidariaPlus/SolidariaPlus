package com.solidaria.savings.application.port.out;

import com.solidaria.savings.application.OutboxEvent;
import java.util.List;

public interface OutboxPort {

    void publish(OutboxEvent event);

    void publish(List<OutboxEvent> events);
}
