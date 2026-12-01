package com.solidariaplus.membership.membermanagement.domain.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record EligibilityHeartbeat(Instant watermark, UUID lastEventId, Instant emittedAt) implements DomainEvent {
    @Override
    public String key() {
        return "heartbeat";
    }
}
