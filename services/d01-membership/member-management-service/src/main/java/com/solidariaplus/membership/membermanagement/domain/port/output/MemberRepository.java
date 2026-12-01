package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberPage;
import com.solidariaplus.membership.membermanagement.domain.model.MemberSearch;
import java.util.Optional;
import java.util.UUID;

public interface MemberRepository {
    /** Persists the aggregate with its eligibility and its pending status and contact changes. */
    void save(Member member);

    Optional<Member> findById(UUID memberId);

    /** Locks the member until the transaction ends, so concurrent changes are serialized. */
    Optional<Member> findForUpdate(UUID memberId);

    boolean existsByIdentityNumberBidx(String identityNumberBidx);

    MemberPage search(MemberSearch search);
}
