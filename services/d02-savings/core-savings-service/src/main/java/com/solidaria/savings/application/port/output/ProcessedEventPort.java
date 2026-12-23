package com.solidaria.savings.application.port.output;

/** Deduplication of consumed Kafka and RabbitMQ deliveries. */
public interface ProcessedEventPort {

    /**
     * Records the event id.
     *
     * @return true if it is the first time the id is seen, false if the delivery is a duplicate
     */
    boolean markProcessed(String eventId);
}
