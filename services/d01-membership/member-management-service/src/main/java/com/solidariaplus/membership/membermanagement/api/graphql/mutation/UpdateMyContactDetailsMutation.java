package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.api.dto.ContactDetailsInput;
import com.solidariaplus.membership.membermanagement.application.service.UpdateMyContactDetailsService;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class UpdateMyContactDetailsMutation {

    private final UpdateMyContactDetailsService updateMyContactDetailsService;

    public UpdateMyContactDetailsMutation(UpdateMyContactDetailsService updateMyContactDetailsService) {
        this.updateMyContactDetailsService = updateMyContactDetailsService;
    }

    @MutationMapping
    public MemberPayload updateMyContactDetails(@Argument ContactDetailsInput input) {
        // In real implementation, memberId would come from authentication context
        MemberId memberId = MemberId.fromString("current-member-id"); // Placeholder

        Member member = updateMyContactDetailsService.updateMyContactDetails(
                memberId,
                new com.solidariaplus.membership.membermanagement.domain.model.ContactDetails(
                        input.getPhone(), input.getEmail(), input.getAddress()),
                Instant.now());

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
