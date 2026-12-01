package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.DomainEvent;
import com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted;
import com.solidariaplus.membership.membermanagement.domain.event.MemberSuspended;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Board decisions on the lifecycle of a member (RF-01-03 to RF-01-06). */
@Service
@Transactional
public class MemberLifecycleService {
    private final MemberChanges changes;
    private final EventPublisherPort events;
    private final AuditTrail audit;
    private final Clock clock;

    public MemberLifecycleService(MemberChanges changes, EventPublisherPort events, AuditTrail audit, Clock clock) {
        this.changes = changes;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public Member admit(UUID memberId, int certificateNumber, LocalDate admissionDate) {
        return apply(
                memberId,
                "MEMBER_ADMITTED",
                (member, now) -> member.admit(certificateNumber, admissionDate, now),
                (member, now) -> new MemberAdmitted(
                        member.memberId(), member.memberNumber(), certificateNumber, admissionDate, now));
    }

    public Member reject(UUID memberId, String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED);
        }
        return apply(memberId, "MEMBER_REJECTED", (member, now) -> member.reject(reason, now), null);
    }

    public Member suspend(UUID memberId) {
        return apply(
                memberId,
                "MEMBER_SUSPENDED",
                Member::suspend,
                (member, now) -> new MemberSuspended(member.memberId(), now));
    }

    public Member reinstate(UUID memberId) {
        return apply(memberId, "MEMBER_REINSTATED", Member::reinstate, null);
    }

    public Member exclude(UUID memberId, AssemblyMinutes minutes) {
        return apply(
                memberId,
                "MEMBER_EXCLUDED",
                (member, now) -> member.exclude(minutes, now),
                (member, now) -> new MembershipEnded(member.memberId(), EndType.EXCLUDED, minutes, now));
    }

    private interface EventFactory {
        DomainEvent create(Member member, Instant now);
    }

    private Member apply(UUID memberId, String action, BiConsumer<Member, Instant> transition, EventFactory event) {
        Instant now = clock.instant();
        Member member = changes.load(memberId);
        transition.accept(member, now);
        if (event != null) {
            events.publish(event.create(member, now));
        }
        // Written in the same transaction as the change: both commit or neither does.
        audit.member(action, memberId);
        changes.saveWithEligibility(member);
        return member;
    }
}
