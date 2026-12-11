package com.solidariaplus.membership.smartkyconboarding.application.dto;

import java.time.Instant;
import java.util.List;

public record BondOpinionDto(
        String proposal,
        String ruleSetVersion,
        List<String> reasonCodes,
        Instant proposedAt,
        String decision,
        String decidedBySub,
        Instant decidedAt) {}
