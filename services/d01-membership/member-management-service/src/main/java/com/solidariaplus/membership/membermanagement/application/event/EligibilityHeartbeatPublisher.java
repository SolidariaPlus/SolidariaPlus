package com.solidariaplus.membership.membermanagement.application.event;

import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.model.PublishedEvent;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.PublishedEventsPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets eligibility replicas measure their freshness (ADR-002). The watermark is the instant of the
 * last event delivered to Kafka; the heartbeat goes through the outbox, so it never overtakes an
 * event that is still pending.
 */
@Component
public class EligibilityHeartbeatPublisher {
    private final EventPublisherPort events;
    private final PublishedEventsPort publishedEvents;
    private final Clock clock;

    public EligibilityHeartbeatPublisher(EventPublisherPort events, PublishedEventsPort publishedEvents, Clock clock) {
        this.events = events;
        this.publishedEvents = publishedEvents;
        this.clock = clock;
    }

    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void publishHeartbeat() {
        Instant now = clock.instant();
        Optional<PublishedEvent> last = publishedEvents.lastPublished();
        events.publish(new EligibilityHeartbeat(
                last.map(PublishedEvent::occurredAt).orElse(now),
                last.map(PublishedEvent::eventId).orElse(null),
                now));
    }
}
