package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiPredicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies what other domains report about a member, once per event id (ADR-049). */
@Service
@Transactional
public class MembershipSignalService {
    private final MemberChanges changes;
    private final ProcessedEventsStore processedEvents;
    private final Clock clock;

    public MembershipSignalService(MemberChanges changes, ProcessedEventsStore processedEvents, Clock clock) {
        this.changes = changes;
        this.processedEvents = processedEvents;
        this.clock = clock;
    }

    public void bondCertified(UUID eventId, UUID memberId) {
        if (!processedEvents.markProcessed(eventId)) {
            return;
        }
        Member member = changes.load(memberId);
        member.certifyBond(clock.instant());
        changes.save(member);
    }

    public void bondRejected(UUID eventId, UUID memberId, String reasonCode) {
        if (!processedEvents.markProcessed(eventId)) {
            return;
        }
        Member member = changes.load(memberId);
        member.reject("Common bond rejected: " + reasonCode, clock.instant());
        changes.saveWithEligibility(member);
    }

    public void restrictionReported(UUID eventId, UUID memberId, Restriction restriction) {
        updateRestriction(eventId, memberId, (member, now) -> member.addRestriction(restriction, now));
    }

    public void restrictionCleared(UUID eventId, UUID memberId, Restriction restriction) {
        updateRestriction(eventId, memberId, (member, now) -> member.removeRestriction(restriction, now));
    }

    private void updateRestriction(UUID eventId, UUID memberId, BiPredicate<Member, Instant> change) {
        if (!processedEvents.markProcessed(eventId)) {
            return;
        }
        Member member = changes.load(memberId);
        if (change.test(member, clock.instant())) {
            changes.saveWithEligibility(member);
        }
    }
}
