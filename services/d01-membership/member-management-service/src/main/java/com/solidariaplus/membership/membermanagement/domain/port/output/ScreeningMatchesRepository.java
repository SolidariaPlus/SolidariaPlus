package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningMatch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScreeningMatchesRepository {
    ScreeningMatch save(ScreeningMatch screeningMatch);

    Optional<ScreeningMatch> findById(UUID matchId);

    Optional<ScreeningMatch> findByListIdAndMemberIdAndListEntryRef(
            UUID listId, MemberId memberId, String listEntryRef);

    List<ScreeningMatch> findByListId(UUID listId);

    List<ScreeningMatch> findByMemberId(MemberId memberId);
}
