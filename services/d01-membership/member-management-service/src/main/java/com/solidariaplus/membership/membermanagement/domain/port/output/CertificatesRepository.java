package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.ContributionCertificate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CertificatesRepository {
    Optional<ContributionCertificate> findByMemberId(UUID memberId);

    /** Active members whose current certificate has not been generated yet. */
    List<UUID> findMembersWithoutCertificate(int limit);

    void save(ContributionCertificate certificate);
}
