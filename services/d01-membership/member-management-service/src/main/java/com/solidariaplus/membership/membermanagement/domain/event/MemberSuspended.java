package com.solidariaplus.membership.membermanagement.domain.event;

import java.time.Instant;
import java.util.UUID;

public record MemberSuspended(UUID memberId, Instant suspendedAt) implements DomainEvent {
    @Override
    public String key() {
        return memberId.toString();
    }
}
