package com.solidariaplus.membership.membermanagement.domain.service;

import com.solidariaplus.membership.membermanagement.domain.error.InvalidStateTransitionException;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;

public final class MemberDomainService {

    private MemberDomainService() {}

    public static void validateCanAdmit(Member member) {
        if (member.getStatus() != MemberStatus.PENDING) {
            throw new InvalidStateTransitionException(member.getStatus().name(), MemberStatus.ACTIVE.name(), "admit");
        }
    }

    public static void validateCanReject(Member member) {
        if (member.getStatus() != MemberStatus.PENDING) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), MemberStatus.WITHDRAWN.name(), "reject");
        }
    }

    public static void validateCanSuspend(Member member) {
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), MemberStatus.SUSPENDED.name(), "suspend");
        }
    }

    public static void validateCanReinstate(Member member) {
        if (member.getStatus() != MemberStatus.SUSPENDED) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), MemberStatus.ACTIVE.name(), "reinstate");
        }
    }

    public static void validateCanExclude(Member member) {
        if (member.getStatus() != MemberStatus.ACTIVE && member.getStatus() != MemberStatus.SUSPENDED) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), MemberStatus.EXCLUDED.name(), "exclude");
        }
    }

    public static void validateCanWithdraw(Member member) {
        if (member.getStatus() != MemberStatus.ACTIVE && member.getStatus() != MemberStatus.SUSPENDED) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), MemberStatus.WITHDRAWN.name(), "withdraw");
        }
    }

    public static void validateCanUpdateContactDetails(Member member) {
        if (member.getStatus() == MemberStatus.EXCLUDED || member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new InvalidStateTransitionException(
                    member.getStatus().name(), member.getStatus().name(), "updateContactDetails");
        }
    }

    public static boolean isValidTransition(MemberStatus from, MemberStatus to) {
        return switch (from) {
            case PENDING -> to == MemberStatus.ACTIVE || to == MemberStatus.WITHDRAWN;
            case ACTIVE -> to == MemberStatus.SUSPENDED || to == MemberStatus.EXCLUDED || to == MemberStatus.WITHDRAWN;
            case SUSPENDED -> to == MemberStatus.ACTIVE || to == MemberStatus.EXCLUDED || to == MemberStatus.WITHDRAWN;
            case EXCLUDED, WITHDRAWN -> false;
        };
    }
}
