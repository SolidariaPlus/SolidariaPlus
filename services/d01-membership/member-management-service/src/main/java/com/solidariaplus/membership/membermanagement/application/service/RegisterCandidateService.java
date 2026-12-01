package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.MemberRegistered;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.service.IdentityNumberRules;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registers a candidate as Pending (RF-01-01, RN-01-01). */
@Service
@Transactional
public class RegisterCandidateService {
    private final MemberRepository members;
    private final CountersRepository counters;
    private final EventPublisherPort events;
    private final EncryptionService encryption;
    private final AuditTrail audit;
    private final Clock clock;

    public RegisterCandidateService(
            MemberRepository members,
            CountersRepository counters,
            EventPublisherPort events,
            EncryptionService encryption,
            AuditTrail audit,
            Clock clock) {
        this.members = members;
        this.counters = counters;
        this.events = events;
        this.encryption = encryption;
        this.audit = audit;
        this.clock = clock;
    }

    public record Command(
            String fullName, String identityNumber, String phone, String email, String address, BondType bondType) {}

    public Member register(Command command) {
        if (!IdentityNumberRules.isValid(command.identityNumber())) {
            throw new DomainException(ErrorCode.IDENTITY_NUMBER_INVALID);
        }
        String blindIndex = encryption.blindIndex(command.identityNumber());
        if (members.existsByIdentityNumberBidx(blindIndex)) {
            throw new DomainException(ErrorCode.IDENTITY_NUMBER_ALREADY_REGISTERED);
        }
        PersonalData personalData = new PersonalData(
                encryption.encrypt(command.fullName()),
                encryption.encrypt(command.identityNumber()),
                blindIndex,
                encryption.encrypt(command.phone()),
                encryption.encrypt(command.email()),
                encryption.encrypt(command.address()));
        String memberNumber = "%06d".formatted(counters.nextValue(CounterName.MEMBER_NUMBER));
        Instant now = clock.instant();
        Member member = Member.register(Uuids.v7(), memberNumber, command.bondType(), personalData, now);
        members.save(member);
        events.publish(new MemberRegistered(member.memberId(), memberNumber, member.bondType(), now));
        audit.member("CANDIDATE_REGISTERED", member.memberId());
        return member;
    }
}
