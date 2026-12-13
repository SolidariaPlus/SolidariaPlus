package com.solidariaplus.membership.smartkyconboarding.application.query;

import com.solidariaplus.membership.smartkyconboarding.domain.model.AccessChannel;
import java.util.UUID;

public record RequestDocumentDownloadQuery(
        UUID documentId, String actorSub, String actorRole, AccessChannel channel, String grantId) {}
