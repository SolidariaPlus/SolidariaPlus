package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.application.service.ReinstateMemberService;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ReinstateMemberMutation {

    private final ReinstateMemberService reinstateMemberService;

    public ReinstateMemberMutation(ReinstateMemberService reinstateMemberService) {
        this.reinstateMemberService = reinstateMemberService;
    }

    @MutationMapping
    public MemberPayload reinstateMember(@Argument String memberId) {
        Member member = reinstateMemberService.reinstateMember(MemberId.fromString(memberId), Instant.now());

        return new MemberPayload(
                member.getMemberId().toString(),
                member.getMemberNumber().getValue(),
                member.getBondType(),
                member.getStatus(),
                member.getAdmissionDate(),
                member.getCertificateNumber() != null
                        ? member.getCertificateNumber().getValue()
                        : null,
                member.getRegisteredAt(),
                member.getEligibility());
    }

    public record MemberPayload(
            String memberId,
            String memberNumber,
            com.solidariaplus.membership.membermanagement.domain.model.BondType bondType,
            com.solidariaplus.membership.membermanagement.domain.model.MemberStatus status,
            java.time.LocalDate admissionDate,
            Integer certificateNumber,
            java.time.Instant registeredAt,
            com.solidariaplus.membership.membermanagement.domain.model.Eligibility eligibility) {}
}
