package com.solidariaplus.membership.membermanagement.application.event.handler;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.event.BondRejected;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class BondRejectedHandler {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;
    private final ProcessedEventsStore processedEventsStore;

    public BondRejectedHandler(
            MemberRepository memberRepository,
            EventPublisherPort eventPublisher,
            ProcessedEventsStore processedEventsStore) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
        this.processedEventsStore = processedEventsStore;
    }

    public void handle(BondRejected event) {
        if (processedEventsStore.isProcessed(event.getEventId())) {
            return; // Idempotent
        }

        Member member = memberRepository
                .findById(event.getMemberId())
                .orElseThrow(
                        () -> new MemberNotFoundException(event.getMemberId().toString()));

        // Bond rejected - reject the candidate
        member.reject(Instant.now());
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded(
                saved.getMemberId(),
                com.solidariaplus.membership.membermanagement.domain.model.EndType.WITHDRAWN,
                null,
                Instant.now()));
        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        processedEventsStore.markProcessed(event.getEventId());
    }
}
