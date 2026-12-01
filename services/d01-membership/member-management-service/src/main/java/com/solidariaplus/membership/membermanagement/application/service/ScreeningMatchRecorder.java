package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.event.ScreeningMatchFound;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningHit;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A match and its event are stored together, and a repeated match publishes nothing. */
@Component
public class ScreeningMatchRecorder {
    private final ScreeningRepository screening;
    private final EventPublisherPort events;

    public ScreeningMatchRecorder(ScreeningRepository screening, EventPublisherPort events) {
        this.screening = screening;
        this.events = events;
    }

    @Transactional
    public void record(UUID memberId, UUID listId, UUID runId, ScreeningHit hit, Instant at) {
        if (screening.saveMatch(memberId, listId, runId, hit, at)) {
            events.publish(
                    new ScreeningMatchFound(memberId, runId, listId, hit.entryRef(), hit.matchType(), hit.score(), at));
        }
    }
}
