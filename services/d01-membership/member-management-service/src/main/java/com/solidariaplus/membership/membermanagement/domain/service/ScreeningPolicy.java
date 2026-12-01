package com.solidariaplus.membership.membermanagement.domain.service;

import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningHit;
import java.util.Optional;

/** Whether a member matches an entry of a restricted list (RF-01-18). */
public final class ScreeningPolicy {

    private ScreeningPolicy() {}

    /** The identity number decides first; otherwise the name, when it reaches the threshold. */
    public static Optional<ScreeningHit> match(
            RestrictedEntry entry, String identityNumber, String fullName, double nameThreshold) {
        if (entry.identityNumber() != null && entry.identityNumber().equals(identityNumber)) {
            return Optional.of(new ScreeningHit(entry.entryRef(), MatchType.IDENTITY_NUMBER, 1.0));
        }
        if (entry.fullName() == null) {
            return Optional.empty();
        }
        double score = NameSimilarity.of(entry.fullName(), fullName);
        return score >= nameThreshold
                ? Optional.of(new ScreeningHit(entry.entryRef(), MatchType.NAME_SIMILARITY, Math.min(score, 1.0)))
                : Optional.empty();
    }
}
