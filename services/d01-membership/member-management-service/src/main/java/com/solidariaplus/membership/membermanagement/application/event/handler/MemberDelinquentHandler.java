package com.solidariaplus.membership.membermanagement.application.event.handler;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.event.MemberDelinquent;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class MemberDelinquentHandler {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;
    private final ProcessedEventsStore processedEventsStore;

    public MemberDelinquentHandler(
            MemberRepository memberRepository,
            EventPublisherPort eventPublisher,
            ProcessedEventsStore processedEventsStore) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
        this.processedEventsStore = processedEventsStore;
    }

    public void handle(MemberDelinquent event) {
        if (processedEventsStore.isProcessed(event.getEventId())) {
            return; // Idempotent
        }

        Member member = memberRepository
                .findById(event.getMemberId())
                .orElseThrow(
                        () -> new MemberNotFoundException(event.getMemberId().toString()));

        member.addRestriction(Restriction.CREDIT_DELINQUENCY, event.getDetectedAt());
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        processedEventsStore.markProcessed(event.getEventId());
    }
}
