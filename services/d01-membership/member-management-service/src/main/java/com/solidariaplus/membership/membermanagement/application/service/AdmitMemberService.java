package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.BondNotCertifiedException;
import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.in.AdmitMemberUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.MemberDomainService;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdmitMemberService implements AdmitMemberUseCase {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;

    public AdmitMemberService(MemberRepository memberRepository, EventPublisherPort eventPublisher) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Member admitMember(
            MemberId memberId, CertificateNumber certificateNumber, LocalDate admissionDate, Instant admittedAt) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new MemberNotFoundException(memberId.toString()));

        MemberDomainService.validateCanAdmit(member);

        if (member.getEligibility()
                .getRestrictions()
                .contains(com.solidariaplus.membership.membermanagement.domain.model.Restriction.PENDING)) {
            throw new BondNotCertifiedException(memberId.toString());
        }

        member.admit(certificateNumber, admissionDate, admittedAt);
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new MemberAdmitted(
                saved.getMemberId(),
                saved.getMemberNumber(),
                saved.getCertificateNumber(),
                saved.getAdmissionDate(),
                admittedAt));
        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        return saved;
    }
}
