package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.api.dto.RegisterCandidateInput;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class RegisterCandidateMutation {

    private final RegisterCandidateService registerCandidateService;

    public RegisterCandidateMutation(RegisterCandidateService registerCandidateService) {
        this.registerCandidateService = registerCandidateService;
    }

    @MutationMapping
    public RegisterCandidatePayload registerCandidate(@Argument RegisterCandidateInput input) {
        Member member = registerCandidateService.registerCandidate(
                input.getFullName(),
                input.getIdentityNumber(),
                input.getBirthDate(),
                input.getPhone(),
                input.getEmail(),
                input.getAddress(),
                input.getBondType(),
                input.getBondEvidenceDescription(),
                Instant.now());

        return new RegisterCandidatePayload(
                member.getMemberId().toString(),
                member.getMemberNumber().getValue(),
                member.getBondType(),
                member.getRegisteredAt());
    }

    public record RegisterCandidatePayload(
            String memberId, String memberNumber, BondType bondType, Instant registeredAt) {}
}
