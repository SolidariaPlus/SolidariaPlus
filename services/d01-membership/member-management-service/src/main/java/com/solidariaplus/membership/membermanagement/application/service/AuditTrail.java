package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.event.AuditRecord;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * AuditRecord of every action (KAN-15 section 5.1), written to the outbox in the transaction of the
 * action: both commit or neither does. Records carry identifiers and codes only, never values.
 */
@Component
public class AuditTrail {
    private final EventPublisherPort events;
    private final CurrentActorPort actors;
    private final Clock clock;

    public AuditTrail(EventPublisherPort events, CurrentActorPort actors, Clock clock) {
        this.events = events;
        this.actors = actors;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void member(String action, UUID memberId) {
        record(action, "Member", memberId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void settlement(String action, UUID memberId, long amountCents) {
        record(action, "Member", memberId, amountCents);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void restrictedList(String action, UUID listId) {
        record(action, "RestrictedList", listId, null);
    }

    private void record(String action, String entityType, UUID entityId, Long amountCents) {
        Actor actor = actors.current();
        events.publish(new AuditRecord(
                Uuids.v7(),
                "ACTION",
                action,
                actor.subject(),
                actor.role(),
                entityType,
                entityId.toString(),
                amountCents,
                "SUCCESS",
                clock.instant()));
    }
}
