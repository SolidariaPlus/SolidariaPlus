package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.in.ReinstateMemberUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.MemberDomainService;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReinstateMemberService implements ReinstateMemberUseCase {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;

    public ReinstateMemberService(MemberRepository memberRepository, EventPublisherPort eventPublisher) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Member reinstateMember(MemberId memberId, Instant reinstatedAt) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new MemberNotFoundException(memberId.toString()));

        MemberDomainService.validateCanReinstate(member);

        member.reinstate(reinstatedAt);
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted(
                saved.getMemberId(),
                saved.getMemberNumber(),
                saved.getCertificateNumber(),
                saved.getAdmissionDate(),
                reinstatedAt));
        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        return saved;
    }
}
