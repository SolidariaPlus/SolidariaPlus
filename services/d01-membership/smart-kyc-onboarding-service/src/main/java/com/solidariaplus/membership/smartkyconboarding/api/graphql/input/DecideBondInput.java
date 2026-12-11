package com.solidariaplus.membership.smartkyconboarding.api.graphql.input;

import java.util.List;
import java.util.UUID;

public record DecideBondInput(UUID kycFileId, String bondType, String decision, List<String> reasonCodes) {}
