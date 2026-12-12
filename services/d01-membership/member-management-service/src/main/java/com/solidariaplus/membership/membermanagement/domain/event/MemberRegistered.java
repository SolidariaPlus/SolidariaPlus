package com.solidariaplus.membership.membermanagement.domain.event;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import java.time.Instant;
import java.util.UUID;

public record MemberRegistered(UUID memberId, String memberNumber, BondType bondType, Instant registeredAt)
        implements DomainEvent {
    @Override
    public String key() {
        return memberId.toString();
    }
}
