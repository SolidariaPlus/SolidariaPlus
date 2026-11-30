package com.solidariaplus.membership.membermanagement.application.event.handler;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.event.BondCertified;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.ProcessedEventsStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional
public class BondCertifiedHandler {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;
    private final ProcessedEventsStore processedEventsStore;

    public BondCertifiedHandler(
            MemberRepository memberRepository,
            EventPublisherPort eventPublisher,
            ProcessedEventsStore processedEventsStore) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
        this.processedEventsStore = processedEventsStore;
    }

    public void handle(BondCertified event) {
        if (processedEventsStore.isProcessed(event.getEventId())) {
            return; // Idempotent
        }

        Member member = memberRepository
                .findById(event.getMemberId())
                .orElseThrow(
                        () -> new MemberNotFoundException(event.getMemberId().toString()));

        // Bond is certified, now the member can be admitted
        // The actual admission is done by the Board via the admitMember use case
        // This handler just ensures the member is in a state ready for admission

        processedEventsStore.markProcessed(event.getEventId());
    }
}
