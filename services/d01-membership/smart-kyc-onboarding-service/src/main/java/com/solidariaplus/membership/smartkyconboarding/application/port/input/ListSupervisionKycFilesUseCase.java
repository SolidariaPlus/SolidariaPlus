package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.KycFileDto;
import com.solidariaplus.membership.smartkyconboarding.application.query.ListSupervisionKycFilesQuery;

public interface ListSupervisionKycFilesUseCase extends ListKycFilesUseCase {
    KycFileDto.ListPage list(ListSupervisionKycFilesQuery query);
}
