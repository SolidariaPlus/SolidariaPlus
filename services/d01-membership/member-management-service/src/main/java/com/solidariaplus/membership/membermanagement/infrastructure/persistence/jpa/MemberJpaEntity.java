package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    @Column(name = "member_number", nullable = false, unique = true, length = 10)
    private String memberNumber;

    @Column(name = "bond_type", nullable = false, length = 50)
    private String bondType;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "admission_date")
    private LocalDate admissionDate;

    @Column(name = "certificate_number")
    private Integer certificateNumber;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "full_name_enc", nullable = false)
    private String fullNameEnc;

    @Column(name = "identity_number_enc", nullable = false)
    private String identityNumberEnc;

    @Column(name = "identity_number_bidx", nullable = false, unique = true)
    private String identityNumberBidx;

    @Column(name = "phone_enc", nullable = false)
    private String phoneEnc;

    @Column(name = "email_enc", nullable = false)
    private String emailEnc;

    @Column(name = "address_enc", nullable = false)
    private String addressEnc;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    public UUID getMemberId() {
        return memberId;
    }

    public void setMemberId(UUID memberId) {
        this.memberId = memberId;
    }

    public String getMemberNumber() {
        return memberNumber;
    }

    public void setMemberNumber(String memberNumber) {
        this.memberNumber = memberNumber;
    }

    public String getBondType() {
        return bondType;
    }

    public void setBondType(String bondType) {
        this.bondType = bondType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDate getAdmissionDate() {
        return admissionDate;
    }

    public void setAdmissionDate(LocalDate admissionDate) {
        this.admissionDate = admissionDate;
    }

    public Integer getCertificateNumber() {
        return certificateNumber;
    }

    public void setCertificateNumber(Integer certificateNumber) {
        this.certificateNumber = certificateNumber;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public void setRegisteredAt(Instant registeredAt) {
        this.registeredAt = registeredAt;
    }

    public String getFullNameEnc() {
        return fullNameEnc;
    }

    public void setFullNameEnc(String fullNameEnc) {
        this.fullNameEnc = fullNameEnc;
    }

    public String getIdentityNumberEnc() {
        return identityNumberEnc;
    }

    public void setIdentityNumberEnc(String identityNumberEnc) {
        this.identityNumberEnc = identityNumberEnc;
    }

    public String getIdentityNumberBidx() {
        return identityNumberBidx;
    }

    public void setIdentityNumberBidx(String identityNumberBidx) {
        this.identityNumberBidx = identityNumberBidx;
    }

    public String getPhoneEnc() {
        return phoneEnc;
    }

    public void setPhoneEnc(String phoneEnc) {
        this.phoneEnc = phoneEnc;
    }

    public String getEmailEnc() {
        return emailEnc;
    }

    public void setEmailEnc(String emailEnc) {
        this.emailEnc = emailEnc;
    }

    public String getAddressEnc() {
        return addressEnc;
    }

    public void setAddressEnc(String addressEnc) {
        this.addressEnc = addressEnc;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }
}
