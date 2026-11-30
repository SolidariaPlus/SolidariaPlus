package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningMatch;
import com.solidariaplus.membership.membermanagement.domain.port.output.ScreeningMatchesRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ScreeningMatchJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.ScreeningMatchJpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class ScreeningMatchesRepositoryAdapter implements ScreeningMatchesRepository {

    private final ScreeningMatchJpaRepository jpaRepository;

    public ScreeningMatchesRepositoryAdapter(ScreeningMatchJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public ScreeningMatch save(ScreeningMatch screeningMatch) {
        ScreeningMatchJpaEntity entity = toEntity(screeningMatch);
        ScreeningMatchJpaEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<ScreeningMatch> findById(UUID matchId) {
        return jpaRepository.findById(matchId).map(this::toDomain);
    }

    @Override
    public Optional<ScreeningMatch> findByListIdAndMemberIdAndListEntryRef(
            UUID listId, MemberId memberId, String listEntryRef) {
        return jpaRepository
                .findByRestrictedList_ListIdAndMember_MemberIdAndListEntryRef(listId, memberId.getValue(), listEntryRef)
                .map(this::toDomain);
    }

    @Override
    public List<ScreeningMatch> findByListId(UUID listId) {
        return jpaRepository.findByRestrictedList_ListId(listId).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<ScreeningMatch> findByMemberId(MemberId memberId) {
        return jpaRepository.findByMember_MemberId(memberId.getValue()).stream()
                .map(this::toDomain)
                .collect(Collectors.toList());
    }

    private ScreeningMatchJpaEntity toEntity(ScreeningMatch screeningMatch) {
        ScreeningMatchJpaEntity entity = new ScreeningMatchJpaEntity();
        entity.setMatchId(screeningMatch.getMatchId());
        entity.setScreeningRunId(screeningMatch.getScreeningRunId());
        entity.setListEntryRef(screeningMatch.getListEntryRef());
        entity.setMatchType(screeningMatch.getMatchType().name());
        entity.setScore(screeningMatch.getScore());
        entity.setDetectedAt(screeningMatch.getDetectedAt());
        return entity;
    }

    private ScreeningMatch toDomain(ScreeningMatchJpaEntity entity) {
        return new ScreeningMatch(
                entity.getMatchId(),
                entity.getRestrictedList().getListId(),
                MemberId.of(entity.getMember().getMemberId()),
                entity.getScreeningRunId(),
                entity.getListEntryRef(),
                MatchType.valueOf(entity.getMatchType()),
                entity.getScore(),
                entity.getDetectedAt());
    }
}
