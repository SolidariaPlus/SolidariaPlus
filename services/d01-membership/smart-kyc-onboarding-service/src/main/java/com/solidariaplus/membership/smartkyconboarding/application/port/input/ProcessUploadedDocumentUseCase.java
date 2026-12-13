package com.solidariaplus.membership.smartkyconboarding.application.port.input;

import com.solidariaplus.membership.smartkyconboarding.application.command.ProcessUploadedDocumentCommand;
import com.solidariaplus.membership.smartkyconboarding.application.dto.ProcessUploadedDocumentDto;

public interface ProcessUploadedDocumentUseCase {
    ProcessUploadedDocumentDto process(ProcessUploadedDocumentCommand command);
}
