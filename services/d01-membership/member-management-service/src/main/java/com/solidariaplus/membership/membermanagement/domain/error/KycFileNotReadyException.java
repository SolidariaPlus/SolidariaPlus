package com.solidariaplus.membership.membermanagement.domain.error;

public class KycFileNotReadyException extends DomainException {
    public KycFileNotReadyException(String memberId) {
        super("KYC_FILE_NOT_READY", "KYC file not ready for member: " + memberId);
    }
}
