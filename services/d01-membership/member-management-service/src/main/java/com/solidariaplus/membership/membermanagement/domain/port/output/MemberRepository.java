package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MemberRepository {
    Member save(Member member);

    Optional<Member> findById(MemberId memberId);

    Optional<Member> findByMemberNumber(MemberNumber memberNumber);

    Optional<Member> findByIdentityNumberBidx(String identityNumberBidx);

    List<Member> findAll(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo,
            int limit,
            int offset);

    long count(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo);

    void delete(Member member);
}
