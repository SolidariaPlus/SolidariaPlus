package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.in.RejectCandidateUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.MemberDomainService;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RejectCandidateService implements RejectCandidateUseCase {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;

    public RejectCandidateService(MemberRepository memberRepository, EventPublisherPort eventPublisher) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Member rejectCandidate(MemberId memberId, String reason, Instant rejectedAt) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new MemberNotFoundException(memberId.toString()));

        MemberDomainService.validateCanReject(member);

        member.reject(rejectedAt);
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded(
                saved.getMemberId(),
                com.solidariaplus.membership.membermanagement.domain.model.EndType.WITHDRAWN,
                null,
                rejectedAt));
        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        return saved;
    }
}
