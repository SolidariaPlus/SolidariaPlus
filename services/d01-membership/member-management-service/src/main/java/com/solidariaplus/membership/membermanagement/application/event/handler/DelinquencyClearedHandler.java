package com.solidariaplus.membership.membermanagement.application.event.handler;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.event.DelinquencyCleared;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class DelinquencyClearedHandler {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;
    private final ProcessedEventsStore processedEventsStore;

    public DelinquencyClearedHandler(
            MemberRepository memberRepository,
            EventPublisherPort eventPublisher,
            ProcessedEventsStore processedEventsStore) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
        this.processedEventsStore = processedEventsStore;
    }

    public void handle(DelinquencyCleared event) {
        if (processedEventsStore.isProcessed(event.getEventId())) {
            return; // Idempotent
        }

        Member member = memberRepository
                .findById(event.getMemberId())
                .orElseThrow(
                        () -> new MemberNotFoundException(event.getMemberId().toString()));

        member.removeRestriction(Restriction.CREDIT_DELINQUENCY, event.getClearedAt());
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        processedEventsStore.markProcessed(event.getEventId());
    }
}
