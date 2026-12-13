package com.solidariaplus.membership.smartkyconboarding.api.graphql.input;

import java.util.UUID;

public record OpenKycFileInput(UUID memberId, String extractionMode) {}
