package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.MemberNotFoundException;
import com.solidariaplus.membership.membermanagement.domain.model.ContactDetails;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.in.UpdateMyContactDetailsUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.MemberDomainService;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UpdateMyContactDetailsService implements UpdateMyContactDetailsUseCase {

    private final MemberRepository memberRepository;
    private final EventPublisherPort eventPublisher;
    private final EncryptionService encryptionService;

    public UpdateMyContactDetailsService(
            MemberRepository memberRepository, EventPublisherPort eventPublisher, EncryptionService encryptionService) {
        this.memberRepository = memberRepository;
        this.eventPublisher = eventPublisher;
        this.encryptionService = encryptionService;
    }

    @Override
    public Member updateMyContactDetails(MemberId memberId, ContactDetails contactDetails, Instant changedAt) {
        Member member =
                memberRepository.findById(memberId).orElseThrow(() -> new MemberNotFoundException(memberId.toString()));

        MemberDomainService.validateCanUpdateContactDetails(member);

        String phoneEnc =
                contactDetails.getPhone() != null ? encryptionService.encrypt(contactDetails.getPhone()) : null;
        String emailEnc =
                contactDetails.getEmail() != null ? encryptionService.encrypt(contactDetails.getEmail()) : null;
        String addressEnc =
                contactDetails.getAddress() != null ? encryptionService.encrypt(contactDetails.getAddress()) : null;

        ContactDetails encryptedDetails = new ContactDetails(phoneEnc, emailEnc, addressEnc);
        member.updateContactDetails(encryptedDetails, changedAt);
        Member saved = memberRepository.save(member);

        eventPublisher.publish(new com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged(
                saved.getMemberId(), saved.getEligibility()));

        return saved;
    }
}
