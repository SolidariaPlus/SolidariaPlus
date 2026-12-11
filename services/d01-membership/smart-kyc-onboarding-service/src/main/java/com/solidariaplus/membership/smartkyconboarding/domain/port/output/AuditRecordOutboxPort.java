package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.DocumentAccessAuthorization;

public interface AuditRecordOutboxPort {
    void append(DocumentAccessAuthorization authorization);
}
