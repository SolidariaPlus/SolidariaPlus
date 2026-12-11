package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.dto.DocumentDownloadDto;
import com.solidariaplus.membership.smartkyconboarding.application.query.RequestDocumentDownloadQuery;

public interface RequestDocumentDownloadUseCase extends GetDocumentDownloadUseCase {
    DocumentDownloadDto request(RequestDocumentDownloadQuery query);
}
