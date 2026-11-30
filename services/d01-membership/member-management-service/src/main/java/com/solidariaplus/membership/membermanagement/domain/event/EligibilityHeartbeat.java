package com.solidariaplus.membership.membermanagement.domain.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class EligibilityHeartbeat {
    private final UUID eventId;
    private final Instant watermark;
    private final UUID lastEventId;
    private final Instant emittedAt;

    public EligibilityHeartbeat(Instant watermark, UUID lastEventId) {
        this.eventId = UUID.randomUUID();
        this.watermark = Objects.requireNonNull(watermark);
        this.lastEventId = lastEventId;
        this.emittedAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public Instant getWatermark() {
        return watermark;
    }

    public UUID getLastEventId() {
        return lastEventId;
    }

    public Instant getEmittedAt() {
        return emittedAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.EligibilityHeartbeat.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        EligibilityHeartbeat that = (EligibilityHeartbeat) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}
