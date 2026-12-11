package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import java.util.Optional;
import java.util.UUID;

/**
 * Output port for KYC file persistence.
 */
public interface KycFileRepository {

    KycFile save(KycFile kycFile);

    Optional<KycFile> findById(UUID kycFileId);

    boolean existsById(UUID kycFileId);
}
