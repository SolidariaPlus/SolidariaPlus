package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.api.dto.AdmitMemberInput;
import com.solidariaplus.membership.membermanagement.application.service.AdmitMemberService;
import com.solidariaplus.membership.membermanagement.domain.model.CertificateNumber;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class AdmitMemberMutation {

    private final AdmitMemberService admitMemberService;

    public AdmitMemberMutation(AdmitMemberService admitMemberService) {
        this.admitMemberService = admitMemberService;
    }

    @MutationMapping
    public AdmitMemberPayload admitMember(@Argument AdmitMemberInput input) {
        Member member = admitMemberService.admitMember(
                MemberId.fromString(input.getMemberId().toString()),
                CertificateNumber.of(input.getCertificateNumber()),
                input.getAdmissionDate(),
                Instant.now());

        return new AdmitMemberPayload(
                member.getMemberId().toString(),
                member.getMemberNumber().getValue(),
                member.getCertificateNumber().getValue(),
                member.getAdmissionDate(),
                Instant.now());
    }

    public record AdmitMemberPayload(
            String memberId, String memberNumber, int certificateNumber, LocalDate admissionDate, Instant admittedAt) {}
}
