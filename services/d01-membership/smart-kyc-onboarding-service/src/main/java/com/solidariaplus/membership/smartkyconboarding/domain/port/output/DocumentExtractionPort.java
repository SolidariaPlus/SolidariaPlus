package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractedFields;
import java.util.UUID;

public interface DocumentExtractionPort {
    ExtractedFields extract(UUID documentId, String objectKey);
}
