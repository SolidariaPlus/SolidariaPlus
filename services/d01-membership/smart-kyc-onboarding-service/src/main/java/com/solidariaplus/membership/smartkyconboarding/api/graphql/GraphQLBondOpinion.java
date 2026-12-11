package com.solidariaplus.membership.smartkyconboarding.api.graphql;

import com.solidariaplus.membership.smartkyconboarding.application.dto.BondOpinionDto;
import java.time.Instant;
import java.util.List;

public record GraphQLBondOpinion(
        String proposal,
        String ruleSetVersion,
        List<String> reasonCodes,
        Instant proposedAt,
        String decision,
        String decidedBySub,
        Instant decidedAt) {

    public static GraphQLBondOpinion from(BondOpinionDto dto) {
        return new GraphQLBondOpinion(
                dto.proposal(),
                dto.ruleSetVersion(),
                dto.reasonCodes(),
                dto.proposedAt(),
                dto.decision(),
                dto.decidedBySub(),
                dto.decidedAt());
    }
}
