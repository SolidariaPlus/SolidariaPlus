package com.solidariaplus.savings.interestandcontributions.application.port.output;

/** Events already consumed. */
public interface ProcessedEventPort {

    /** False when the event was processed before. */
    boolean markProcessed(String eventId);
}
