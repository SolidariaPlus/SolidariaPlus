package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import java.util.Optional;
import java.util.UUID;

public interface KycFileRepositoryPort {
    /**
     * Saves the aggregate only if the stored version equals {@code expectedVersion}.
     *
     * <p>Adapters must enforce this condition atomically with persistence.
     */
    KycFile save(KycFile kycFile, int expectedVersion);

    Optional<KycFile> findById(UUID fileId);

    boolean existsById(UUID fileId);
}
