package com.solidariaplus.membership.smartkyconboarding.domain.service;

import com.solidariaplus.membership.smartkyconboarding.domain.error.DomainException;
import com.solidariaplus.membership.smartkyconboarding.domain.error.ErrorCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.KycFileRepositoryPort;
import java.util.UUID;

/**
 * Domain service for KYC file business rules. Framework-free.
 */
public class KycFileDomainService {

    private final KycFileRepositoryPort kycFileRepository;

    public KycFileDomainService(KycFileRepositoryPort kycFileRepository) {
        this.kycFileRepository = kycFileRepository;
    }

    public void ensureNotAlreadyOpen(UUID kycFileId) {
        if (kycFileRepository.existsById(kycFileId)) {
            throw new DomainException(ErrorCode.KYC_FILE_ALREADY_OPEN, "KYC file already open: " + kycFileId);
        }
    }

    public KycFile requireExists(UUID kycFileId) {
        return kycFileRepository
                .findById(kycFileId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "KYC file not found: " + kycFileId));
    }
}
