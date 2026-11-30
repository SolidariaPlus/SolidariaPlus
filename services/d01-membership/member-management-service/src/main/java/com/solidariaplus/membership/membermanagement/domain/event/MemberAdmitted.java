package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public final class MemberAdmitted {
    private final UUID eventId;
    private final MemberId memberId;
    private final MemberNumber memberNumber;
    private final CertificateNumber certificateNumber;
    private final LocalDate admissionDate;
    private final Instant admittedAt;
    private final Instant occurredAt;

    public MemberAdmitted(
            MemberId memberId,
            MemberNumber memberNumber,
            CertificateNumber certificateNumber,
            LocalDate admissionDate,
            Instant admittedAt) {
        this.eventId = UUID.randomUUID();
        this.memberId = Objects.requireNonNull(memberId);
        this.memberNumber = Objects.requireNonNull(memberNumber);
        this.certificateNumber = Objects.requireNonNull(certificateNumber);
        this.admissionDate = Objects.requireNonNull(admissionDate);
        this.admittedAt = Objects.requireNonNull(admittedAt);
        this.occurredAt = Instant.now();
    }

    public UUID getEventId() {
        return eventId;
    }

    public MemberId getMemberId() {
        return memberId;
    }

    public MemberNumber getMemberNumber() {
        return memberNumber;
    }

    public CertificateNumber getCertificateNumber() {
        return certificateNumber;
    }

    public LocalDate getAdmissionDate() {
        return admissionDate;
    }

    public Instant getAdmittedAt() {
        return admittedAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getEventType() {
        return "ec.solidariaplus.membership.MemberAdmitted.v1";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MemberAdmitted that = (MemberAdmitted) o;
        return Objects.equals(eventId, that.eventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventId);
    }
}
