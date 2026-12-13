package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;

/**
 * Input port for listing KYC files (gRPC ListKycFiles).
 */
public interface ListKycFilesUseCase {

    KycFileDto.ListPage list(String supervision, int page, int range);
}
