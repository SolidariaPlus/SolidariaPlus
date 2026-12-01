package com.solidariaplus.membership.membermanagement.domain.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MemberAdmitted(
        UUID memberId, String memberNumber, int certificateNumber, LocalDate admissionDate, Instant admittedAt)
        implements DomainEvent {
    @Override
    public String key() {
        return memberId.toString();
    }
}
