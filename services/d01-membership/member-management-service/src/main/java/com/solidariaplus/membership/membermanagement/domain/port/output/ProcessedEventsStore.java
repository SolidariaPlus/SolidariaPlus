package com.solidariaplus.membership.membermanagement.domain.port.output;

import java.util.UUID;

public interface ProcessedEventsStore {
    boolean isProcessed(UUID eventId);

    void markProcessed(UUID eventId);
}
