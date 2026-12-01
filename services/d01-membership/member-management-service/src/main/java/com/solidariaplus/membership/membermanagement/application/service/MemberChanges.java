package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Loads and saves members for the use cases that change them; callers own the transaction. */
@Component
public class MemberChanges {
    private final MemberRepository members;
    private final EventPublisherPort events;
    private final EligibilityCachePort cache;

    public MemberChanges(MemberRepository members, EventPublisherPort events, EligibilityCachePort cache) {
        this.members = members;
        this.events = events;
        this.cache = cache;
    }

    public Member load(UUID memberId) {
        return members.findForUpdate(memberId).orElseThrow(() -> new DomainException(ErrorCode.MEMBER_NOT_FOUND));
    }

    public void save(Member member) {
        members.save(member);
    }

    /**
     * Saves a member whose eligibility changed: EligibilityChanged goes to the outbox in this
     * transaction and the cache entry is replaced after the commit (ADR-001).
     */
    public void saveWithEligibility(Member member) {
        members.save(member);
        events.publish(EligibilityChanged.of(member.memberId(), member.eligibility()));
        UUID memberId = member.memberId();
        Eligibility eligibility = member.eligibility();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.put(memberId, eligibility);
            }
        });
    }
}
