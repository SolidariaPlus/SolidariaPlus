package com.solidariaplus.membership.membermanagement.application.query;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberPage;
import com.solidariaplus.membership.membermanagement.domain.model.MemberSearch;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberQueryService {
    private final MemberRepository members;
    private final EligibilityCachePort cache;

    public MemberQueryService(MemberRepository members, EligibilityCachePort cache) {
        this.members = members;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public Member member(UUID memberId) {
        return members.findById(memberId).orElseThrow(() -> new DomainException(ErrorCode.MEMBER_NOT_FOUND));
    }

    /**
     * Cache aside: the database answers on a miss or when the cache is unavailable. Not transactional,
     * so a cache hit takes no database connection (RNF-01-01).
     */
    public Eligibility eligibility(UUID memberId) {
        return cache.get(memberId).orElseGet(() -> {
            Eligibility eligibility = member(memberId).eligibility();
            cache.put(memberId, eligibility);
            return eligibility;
        });
    }

    @Transactional(readOnly = true)
    public MemberPage search(MemberSearch search) {
        return members.search(search);
    }
}
