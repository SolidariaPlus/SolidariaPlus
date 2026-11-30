package com.solidariaplus.membership.membermanagement.application.query;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class EligibilityQueryService {

    private final EligibilityRepository eligibilityRepository;
    private final EligibilityCachePort eligibilityCache;

    public EligibilityQueryService(EligibilityRepository eligibilityRepository, EligibilityCachePort eligibilityCache) {
        this.eligibilityRepository = eligibilityRepository;
        this.eligibilityCache = eligibilityCache;
    }

    public Optional<Eligibility> getEligibility(MemberId memberId) {
        // Try cache first
        Optional<Eligibility> cached = eligibilityCache.get(memberId);
        if (cached.isPresent()) {
            return cached;
        }

        // Fallback to database
        Optional<Eligibility> fromDb = eligibilityRepository.findByMemberId(memberId);
        fromDb.ifPresent(e -> eligibilityCache.put(memberId, e));
        return fromDb;
    }

    public void refreshCache(MemberId memberId) {
        eligibilityCache.evict(memberId);
        eligibilityRepository.findByMemberId(memberId).ifPresent(e -> eligibilityCache.put(memberId, e));
    }
}
