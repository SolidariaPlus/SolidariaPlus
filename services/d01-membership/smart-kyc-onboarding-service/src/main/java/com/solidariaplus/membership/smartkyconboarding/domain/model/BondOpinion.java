package com.solidariaplus.membership.smartkyconboarding.domain.model;

import java.time.Instant;
import java.util.List;

public record BondOpinion(
        String proposal,
        String ruleSetVersion,
        List<String> reasonCodes,
        Instant proposedAt,
        String decision,
        String decidedBySub,
        Instant decidedAt) {}
