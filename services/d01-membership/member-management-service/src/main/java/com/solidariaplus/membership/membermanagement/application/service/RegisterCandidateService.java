package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.IdentityNumberAlreadyRegisteredException;
import com.solidariaplus.membership.membermanagement.domain.error.IdentityNumberInvalidException;
import com.solidariaplus.membership.membermanagement.domain.event.MemberRegistered;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.port.in.RegisterCandidateUseCase;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RegisterCandidateService implements RegisterCandidateUseCase {

    private final MemberRepository memberRepository;
    private final CountersRepository countersRepository;
    private final EventPublisherPort eventPublisher;
    private final EncryptionService encryptionService;

    public RegisterCandidateService(
            MemberRepository memberRepository,
            CountersRepository countersRepository,
            EventPublisherPort eventPublisher,
            EncryptionService encryptionService) {
        this.memberRepository = memberRepository;
        this.countersRepository = countersRepository;
        this.eventPublisher = eventPublisher;
        this.encryptionService = encryptionService;
    }

    @Override
    public Member registerCandidate(
            String fullName,
            String identityNumber,
            String birthDate,
            String phone,
            String email,
            String address,
            BondType bondType,
            String bondEvidenceDescription,
            Instant registeredAt) {
        validateIdentityNumber(identityNumber);

        String identityNumberBidx = encryptionService.blindIndex(identityNumber);
        if (memberRepository.findByIdentityNumberBidx(identityNumberBidx).isPresent()) {
            throw new IdentityNumberAlreadyRegisteredException(identityNumber);
        }

        long memberNumberValue = countersRepository.nextValue(CounterName.MEMBER_NUMBER);
        MemberNumber memberNumber = MemberNumber.of(String.format("%06d", memberNumberValue));
        MemberId memberId = MemberId.random();

        String fullNameEnc = encryptionService.encrypt(fullName);
        String identityNumberEnc = encryptionService.encrypt(identityNumber);
        String phoneEnc = encryptionService.encrypt(phone);
        String emailEnc = encryptionService.encrypt(email);
        String addressEnc = encryptionService.encrypt(address);

        Member member = Member.registerCandidate(
                memberId,
                memberNumber,
                bondType,
                fullNameEnc,
                identityNumberEnc,
                identityNumberBidx,
                phoneEnc,
                emailEnc,
                addressEnc,
                registeredAt);

        Member saved = memberRepository.save(member);
        eventPublisher.publish(new MemberRegistered(
                saved.getMemberId(), saved.getMemberNumber(), saved.getBondType(), saved.getRegisteredAt()));

        return saved;
    }

    private void validateIdentityNumber(String identityNumber) {
        if (identityNumber == null || identityNumber.trim().isEmpty()) {
            throw new IdentityNumberInvalidException(identityNumber);
        }
        if (!identityNumber.matches("^[0-9]{10}$")) {
            throw new IdentityNumberInvalidException(identityNumber);
        }
    }
}
