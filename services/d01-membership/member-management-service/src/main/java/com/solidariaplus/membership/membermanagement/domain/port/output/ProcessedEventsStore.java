package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.util.UUID;

public interface ProcessedEventsStore {
    /** Returns {@code false} when the event had already been processed (ADR-049). */
    boolean markProcessed(UUID eventId);
}
