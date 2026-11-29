package com.solidariaplus.membership.membermanagement.domain.port.in;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import java.time.Instant;

public interface RegisterCandidateUseCase {
    Member registerCandidate(
            String fullName,
            String identityNumber,
            String birthDate,
            String phone,
            String email,
            String address,
            BondType bondType,
            String bondEvidenceDescription,
            Instant registeredAt);
}
