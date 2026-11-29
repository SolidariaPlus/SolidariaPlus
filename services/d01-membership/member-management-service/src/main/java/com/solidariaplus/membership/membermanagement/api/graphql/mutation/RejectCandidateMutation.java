package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.application.service.RejectCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class RejectCandidateMutation {

    private final RejectCandidateService rejectCandidateService;

    public RejectCandidateMutation(RejectCandidateService rejectCandidateService) {
        this.rejectCandidateService = rejectCandidateService;
    }

    @MutationMapping
    public Boolean rejectCandidate(@Argument String memberId, @Argument String reason) {
        rejectCandidateService.rejectCandidate(MemberId.fromString(memberId), reason, Instant.now());
        return true;
    }
}
