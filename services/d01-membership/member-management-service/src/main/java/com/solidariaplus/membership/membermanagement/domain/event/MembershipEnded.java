package com.solidariaplus.membership.membermanagement.domain.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MembershipEnded(UUID memberId, EndType endType, AssemblyMinutes assemblyMinutes, Instant endedAt)
        implements DomainEvent {
    @Override
    public String key() {
        return memberId.toString();
    }
}
