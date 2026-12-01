package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.PublishedEvent;
import java.util.Optional;

public interface PublishedEventsPort {
    /** The newest member event delivered to Kafka; heartbeats are not counted. */
    Optional<PublishedEvent> lastPublished();
}
