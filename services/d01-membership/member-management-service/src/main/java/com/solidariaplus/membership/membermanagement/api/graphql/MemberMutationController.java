package com.solidariaplus.membership.membermanagement.api.graphql;

import com.solidariaplus.membership.membermanagement.api.dto.AdmitMemberInput;
import com.solidariaplus.membership.membermanagement.api.dto.ContactDetailsInput;
import com.solidariaplus.membership.membermanagement.api.dto.ExcludeMemberInput;
import com.solidariaplus.membership.membermanagement.api.dto.RegisterCandidateInput;
import com.solidariaplus.membership.membermanagement.api.dto.RequestWithdrawalInput;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.AdmittedMember;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.MemberView;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.MembershipEndedResult;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.RegisteredCandidate;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.RestrictedListUpload;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.SettlementView;
import com.solidariaplus.membership.membermanagement.api.graphql.Views.SuspendedMember;
import com.solidariaplus.membership.membermanagement.application.service.MemberLifecycleService;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.application.service.RestrictedListUploadService;
import com.solidariaplus.membership.membermanagement.application.service.UpdateMyContactDetailsService;
import com.solidariaplus.membership.membermanagement.application.service.WithdrawalService;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListUploadRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

@Controller
public class MemberMutationController {
    private final RegisterCandidateService registration;
    private final MemberLifecycleService lifecycle;
    private final UpdateMyContactDetailsService contactDetails;
    private final RestrictedListUploadService restrictedLists;
    private final WithdrawalService withdrawals;

    public MemberMutationController(
            RegisterCandidateService registration,
            MemberLifecycleService lifecycle,
            UpdateMyContactDetailsService contactDetails,
            RestrictedListUploadService restrictedLists,
            WithdrawalService withdrawals) {
        this.registration = registration;
        this.lifecycle = lifecycle;
        this.contactDetails = contactDetails;
        this.restrictedLists = restrictedLists;
        this.withdrawals = withdrawals;
    }

    @MutationMapping
    @PreAuthorize(Permissions.TELLER)
    public RegisteredCandidate registerCandidate(@Argument @Valid RegisterCandidateInput input) {
        Member member = registration.register(new RegisterCandidateService.Command(
                input.fullName(),
                input.identityNumber(),
                input.phone(),
                input.email(),
                input.address(),
                input.bondType()));
        return new RegisteredCandidate(
                member.memberId(), member.memberNumber(), member.bondType(), Views.utc(member.registeredAt()));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public AdmittedMember admitMember(@Argument @Valid AdmitMemberInput input) {
        Member member = lifecycle.admit(input.memberId(), input.certificateNumber(), input.admissionDate());
        return new AdmittedMember(
                member.memberId(),
                member.memberNumber(),
                member.certificateNumber(),
                member.admissionDate(),
                Views.utc(member.eligibility().effectiveAt()));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public boolean rejectCandidate(@Argument UUID memberId, @Argument String reason) {
        lifecycle.reject(memberId, reason);
        return true;
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public SuspendedMember suspendMember(@Argument UUID memberId) {
        Member member = lifecycle.suspend(memberId);
        return new SuspendedMember(
                member.memberId(), Views.utc(member.eligibility().effectiveAt()));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public MemberView reinstateMember(@Argument UUID memberId) {
        return MemberView.of(lifecycle.reinstate(memberId));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public MembershipEndedResult excludeMember(@Argument @Valid ExcludeMemberInput input) {
        if (input.assemblyMinutes().number().isBlank()) {
            throw new DomainException(ErrorCode.ASSEMBLY_MINUTES_REQUIRED);
        }
        AssemblyMinutes minutes = new AssemblyMinutes(
                input.assemblyMinutes().number(), input.assemblyMinutes().date());
        Member member = lifecycle.exclude(input.memberId(), minutes);
        return new MembershipEndedResult(
                member.memberId(),
                EndType.EXCLUDED,
                minutes,
                Views.utc(member.eligibility().effectiveAt()));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public SettlementView requestWithdrawal(
            @Argument @Valid RequestWithdrawalInput input, @AuthenticationPrincipal Jwt token) {
        return SettlementView.of(withdrawals.request(
                input.memberId(),
                input.positionCents(),
                input.obligationsCents(),
                UUID.fromString(token.getSubject())));
    }

    @MutationMapping
    @PreAuthorize(Permissions.BOARD)
    public SettlementView authorizeWithdrawal(@Argument UUID settlementId, @AuthenticationPrincipal Jwt token) {
        return SettlementView.of(withdrawals.authorize(settlementId, UUID.fromString(token.getSubject())));
    }

    @MutationMapping
    @PreAuthorize(Permissions.MEMBER)
    public MemberView updateMyContactDetails(
            @Argument @Valid ContactDetailsInput input, @AuthenticationPrincipal Jwt token) {
        return MemberView.of(
                contactDetails.update(Permissions.memberIdOf(token), input.phone(), input.email(), input.address()));
    }

    @MutationMapping
    @PreAuthorize(Permissions.COMPLIANCE_DELEGATE)
    public RestrictedListUpload requestRestrictedListUpload(
            @Argument String filename, @Argument String contentType, @AuthenticationPrincipal Jwt token) {
        RestrictedListUploadRequest upload =
                restrictedLists.request(filename, contentType, UUID.fromString(token.getSubject()));
        return new RestrictedListUpload(upload.presignedUrl(), upload.listId(), Views.utc(upload.expiresAt()));
    }
}
