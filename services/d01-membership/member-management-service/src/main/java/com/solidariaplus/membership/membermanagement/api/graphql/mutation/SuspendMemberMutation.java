package com.solidariaplus.membership.membermanagement.api.graphql.mutation;

import com.solidariaplus.membership.membermanagement.application.service.SuspendMemberService;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class SuspendMemberMutation {

    private final SuspendMemberService suspendMemberService;

    public SuspendMemberMutation(SuspendMemberService suspendMemberService) {
        this.suspendMemberService = suspendMemberService;
    }

    @MutationMapping
    public SuspendedMemberPayload suspendMember(@Argument String memberId) {
        Member member = suspendMemberService.suspendMember(MemberId.fromString(memberId), Instant.now());

        return new SuspendedMemberPayload(member.getMemberId().toString(), Instant.now());
    }

    public record SuspendedMemberPayload(String memberId, Instant suspendedAt) {}
}
