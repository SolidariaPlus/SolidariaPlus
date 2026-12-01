package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.ScreeningHit;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningSubject;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ScreeningRepository {
    /** Candidates and members, paged by identifier; pass {@code null} for the first page. */
    List<ScreeningSubject> subjectsAfter(UUID memberId, int limit);

    /** Admitted members that have not been screened yet. */
    List<ScreeningSubject> admittedNotScreened(int limit);

    void markScreened(UUID memberId, Instant at);

    /** Returns {@code false} when this entry of this list was already matched to the member. */
    boolean saveMatch(UUID memberId, UUID listId, UUID runId, ScreeningHit hit, Instant at);
}
