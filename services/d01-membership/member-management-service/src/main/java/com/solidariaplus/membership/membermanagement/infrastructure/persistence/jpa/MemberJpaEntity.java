package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "members")
public class MemberJpaEntity {
    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "member_number", nullable = false, length = 10, updatable = false)
    private String memberNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "bond_type", nullable = false, length = 50, updatable = false)
    private BondType bondType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Column(name = "admission_date")
    private LocalDate admissionDate;

    @Column(name = "certificate_number")
    private Integer certificateNumber;

    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

    @Column(name = "bond_certified_at")
    private Instant bondCertifiedAt;

    @Column(name = "full_name_enc", nullable = false)
    private String fullNameEnc;

    @Column(name = "identity_number_enc", nullable = false)
    private String identityNumberEnc;

    @Column(name = "identity_number_bidx", nullable = false)
    private String identityNumberBidx;

    @Column(name = "phone_enc", nullable = false)
    private String phoneEnc;

    @Column(name = "email_enc", nullable = false)
    private String emailEnc;

    @Column(name = "address_enc", nullable = false)
    private String addressEnc;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected MemberJpaEntity() {}

    public MemberJpaEntity(UUID memberId) {
        this.memberId = memberId;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public void copyFrom(Member.State state) {
        memberNumber = state.memberNumber();
        bondType = state.bondType();
        status = state.status();
        admissionDate = state.admissionDate();
        certificateNumber = state.certificateNumber();
        registeredAt = state.registeredAt();
        bondCertifiedAt = state.bondCertifiedAt();
        PersonalData personal = state.personalData();
        fullNameEnc = personal.fullNameEnc();
        identityNumberEnc = personal.identityNumberEnc();
        identityNumberBidx = personal.identityNumberBidx();
        phoneEnc = personal.phoneEnc();
        emailEnc = personal.emailEnc();
        addressEnc = personal.addressEnc();
    }

    public Member toDomain(Eligibility eligibility) {
        return Member.reconstitute(new Member.State(
                memberId,
                memberNumber,
                bondType,
                registeredAt,
                status,
                admissionDate,
                certificateNumber,
                bondCertifiedAt,
                eligibility,
                new PersonalData(fullNameEnc, identityNumberEnc, identityNumberBidx, phoneEnc, emailEnc, addressEnc)));
    }
}
