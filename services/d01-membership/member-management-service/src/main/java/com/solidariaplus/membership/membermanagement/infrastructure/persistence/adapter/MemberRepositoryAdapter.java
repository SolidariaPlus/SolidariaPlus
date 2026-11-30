package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberJpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class MemberRepositoryAdapter implements MemberRepository {

    private final MemberJpaRepository jpaRepository;

    public MemberRepositoryAdapter(MemberJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Member save(Member member) {
        MemberJpaEntity entity = toEntity(member);
        MemberJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<Member> findById(MemberId memberId) {
        return jpaRepository.findById(memberId.getValue()).map(this::toDomain);
    }

    @Override
    public Optional<Member> findByMemberNumber(MemberNumber memberNumber) {
        return jpaRepository.findByMemberNumber(memberNumber.getValue()).map(this::toDomain);
    }

    @Override
    public Optional<Member> findByIdentityNumberBidx(String identityNumberBidx) {
        return jpaRepository.findByIdentityNumberBidx(identityNumberBidx).map(this::toDomain);
    }

    @Override
    public List<Member> findAll(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo,
            int limit,
            int offset) {
        return jpaRepository
                .findWithFilters(
                        status != null ? status.name() : null,
                        bondType != null ? bondType.name() : null,
                        memberNumber != null ? memberNumber.getValue() : null,
                        registeredFrom,
                        registeredTo)
                .stream()
                .skip(offset)
                .limit(limit)
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public long count(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo) {
        return jpaRepository.countWithFilters(
                status != null ? status.name() : null,
                bondType != null ? bondType.name() : null,
                memberNumber != null ? memberNumber.getValue() : null,
                registeredFrom,
                registeredTo);
    }

    @Override
    public void delete(Member member) {
        jpaRepository.deleteById(member.getMemberId().getValue());
    }

    private MemberJpaEntity toEntity(Member member) {
        MemberJpaEntity entity = new MemberJpaEntity();
        entity.setMemberId(member.getMemberId().getValue());
        entity.setMemberNumber(member.getMemberNumber().getValue());
        entity.setBondType(member.getBondType().name());
        entity.setStatus(member.getStatus().name());
        entity.setAdmissionDate(member.getAdmissionDate());
        entity.setCertificateNumber(
                member.getCertificateNumber() != null
                        ? member.getCertificateNumber().getValue()
                        : null);
        entity.setRegisteredAt(member.getRegisteredAt());
        entity.setFullNameEnc(member.getFullNameEnc());
        entity.setIdentityNumberEnc(member.getIdentityNumberEnc());
        entity.setIdentityNumberBidx(member.getIdentityNumberBidx());
        entity.setPhoneEnc(member.getPhoneEnc());
        entity.setEmailEnc(member.getEmailEnc());
        entity.setAddressEnc(member.getAddressEnc());
        entity.setVersion(member.getVersion());
        return entity;
    }

    private Member toDomain(MemberJpaEntity entity) {
        Member member = Member.registerCandidate(
                MemberId.of(entity.getMemberId()),
                MemberNumber.of(entity.getMemberNumber()),
                BondType.valueOf(entity.getBondType()),
                entity.getFullNameEnc(),
                entity.getIdentityNumberEnc(),
                entity.getIdentityNumberBidx(),
                entity.getPhoneEnc(),
                entity.getEmailEnc(),
                entity.getAddressEnc(),
                entity.getRegisteredAt());

        // Set the actual state
        member.setStatus(MemberStatus.valueOf(entity.getStatus()));
        member.setAdmissionDate(entity.getAdmissionDate());
        member.setCertificateNumber(
                entity.getCertificateNumber() != null
                        ? com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber.of(
                                entity.getCertificateNumber())
                        : null);
        member.setVersion(entity.getVersion());

        return member;
    }
}
