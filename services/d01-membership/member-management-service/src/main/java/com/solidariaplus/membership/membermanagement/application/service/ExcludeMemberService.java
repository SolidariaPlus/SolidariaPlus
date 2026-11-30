package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.AssemblyMinutesRequiredException;
import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.in.ExcludeMemberUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.MemberDomainService;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ExcludeMemberService implements ExcludeMemberUseCase {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;

    public ExcludeMemberService(MemberRepository memberRepository, EventPublisherPort eventPublisher) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Member excludeMember(MemberId memberId, AssemblyMinutes assemblyMinutes, Instant excludedAt) {
        if (assemblyMinutes == null) {
            throw new AssemblyMinutesRequiredException();
        }

        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new MemberNotFoundException(memberId.toString()));

        MemberDomainService.validateCanExclude(member);

        member.exclude(assemblyMinutes, excludedAt);
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded(
                saved.getMemberId(),
                com.solidariaplus.membership.membermanagement.domain.model.EndType.EXCLUDED,
                assemblyMinutes,
                excludedAt));
        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        return saved;
    }
}
