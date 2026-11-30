package com.solidariaplus.membership.membermanagement.application.query;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.MemberNumber;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class MemberQueryService {

    private final MemberRepository memberRepository;

    public MemberQueryService(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public Optional<Member> findById(MemberId memberId) {
        return memberRepository.findById(memberId);
    }

    public Optional<Member> findByMemberNumber(MemberNumber memberNumber) {
        return memberRepository.findByMemberNumber(memberNumber);
    }

    public List<Member> findAll(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo,
            int limit,
            int offset) {
        return memberRepository.findAll(status, bondType, memberNumber, registeredFrom, registeredTo, limit, offset);
    }

    public long count(
            MemberStatus status,
            BondType bondType,
            MemberNumber memberNumber,
            LocalDate registeredFrom,
            LocalDate registeredTo) {
        return memberRepository.count(status, bondType, memberNumber, registeredFrom, registeredTo);
    }
}
