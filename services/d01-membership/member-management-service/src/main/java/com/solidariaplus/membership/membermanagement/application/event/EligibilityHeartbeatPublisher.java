package com.solidariaplus.membership.membermanagement.application.event;

import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import java.time.Clock;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Lets eligibility replicas measure their freshness (ADR-002). */
@Component
public class EligibilityHeartbeatPublisher {
    private final EventPublisherPort events;
    private final Clock clock;

    public EligibilityHeartbeatPublisher(EventPublisherPort events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void publishHeartbeat() {
        Instant now = clock.instant();
        events.publish(new EligibilityHeartbeat(now, null, now));
    }
}
