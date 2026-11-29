package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.api.dto.ExcludeMemberInput;
import com.solidariaplus.membership.membermanagement.application.service.ExcludeMemberService;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ExcludeMemberMutation {

    private final ExcludeMemberService excludeMemberService;

    public ExcludeMemberMutation(ExcludeMemberService excludeMemberService) {
        this.excludeMemberService = excludeMemberService;
    }

    @MutationMapping
    public MembershipEndedPayload excludeMember(@Argument ExcludeMemberInput input) {
        AssemblyMinutes assemblyMinutes = new AssemblyMinutes(
                input.getAssemblyMinutes().getNumber(),
                input.getAssemblyMinutes().getDate());

        Member member = excludeMemberService.excludeMember(
                MemberId.fromString(input.getMemberId().toString()), assemblyMinutes, Instant.now());

        return new MembershipEndedPayload(
                member.getMemberId().toString(),
                com.solidariaplus.membership.membermanagement.domain.model.EndType.EXCLUDED,
                new AssemblyMinutesPayload(assemblyMinutes.getNumber(), assemblyMinutes.getDate()),
                Instant.now());
    }

    public record MembershipEndedPayload(
            String memberId,
            com.solidariaplus.membership.membermanagement.domain.model.EndType endType,
            AssemblyMinutesPayload assemblyMinutes,
            Instant endedAt) {}

    public record AssemblyMinutesPayload(String number, LocalDate date) {}
}
