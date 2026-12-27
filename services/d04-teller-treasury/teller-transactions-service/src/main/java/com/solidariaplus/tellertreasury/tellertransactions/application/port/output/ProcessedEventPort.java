package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import java.util.UUID;

public interface ProcessedEventPort {

    /** False when the event was already consumed. */
    boolean markProcessed(UUID eventId, String eventType);
}
