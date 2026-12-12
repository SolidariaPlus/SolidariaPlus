package com.solidaria.savings.application.port.output;

public interface EventPublisher {

    void publish(String eventType, String payload);
}
