package com.solidariaplus.membership.membermanagement.domain.port.in;

import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;

public interface ExcludeMemberUseCase {
    Member excludeMember(MemberId memberId, AssemblyMinutes assemblyMinutes, Instant excludedAt);
}
