package com.solidariaplus.membership.membermanagement.application.event;

import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class EligibilityHeartbeatPublisher {

    private final EligibilityCachePort eligibilityCache;
    private final EventPublisherPort eventPublisher;

    public EligibilityHeartbeatPublisher(EligibilityCachePort eligibilityCache, EventPublisherPort eventPublisher) {
        this.eligibilityCache = eligibilityCache;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedRate = 60000) // Every minute
    public void publishHeartbeat() {
        // In a real implementation, we would track the watermark from processed events
        // For now, we emit a heartbeat with current time as watermark
        Instant watermark = Instant.now();
        UUID lastEventId = UUID.randomUUID(); // Would be actual last event ID

        EligibilityHeartbeat heartbeat = new EligibilityHeartbeat(watermark, lastEventId);
        eventPublisher.publish(heartbeat);
    }
}
