package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberPage;
import com.solidariaplus.membership.membermanagement.domain.model.MemberSearch;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatusChange;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.EligibilityJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.EligibilityJpaRepository;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberJpaEntity;
import com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa.MemberJpaRepository;
import jakarta.persistence.criteria.Predicate;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class MemberRepositoryAdapter implements MemberRepository {
    private static final String NUMBER = "memberNumber";

    private final MemberJpaRepository members;
    private final EligibilityJpaRepository eligibilities;
    private final CountersRepository counters;
    private final JdbcClient jdbc;

    public MemberRepositoryAdapter(
            MemberJpaRepository members,
            EligibilityJpaRepository eligibilities,
            CountersRepository counters,
            JdbcClient jdbc) {
        this.members = members;
        this.eligibilities = eligibilities;
        this.counters = counters;
        this.jdbc = jdbc;
    }

    @Override
    public void save(Member member) {
        MemberJpaEntity entity =
                members.findById(member.memberId()).orElseGet(() -> new MemberJpaEntity(member.memberId()));
        entity.copyFrom(member.state());
        // Flushed first: the change records below reference the member row.
        members.saveAndFlush(entity);

        EligibilityJpaEntity eligibility =
                eligibilities.findById(member.memberId()).orElseGet(() -> new EligibilityJpaEntity(member.memberId()));
        eligibility.copyFrom(member.eligibility());
        eligibilities.save(eligibility);

        member.drainStatusChanges().forEach(change -> insertStatusChange(member.memberId(), change));
        member.drainContactChanges().forEach(changedAt -> insertContactChange(member.memberId(), changedAt));
    }

    private void insertStatusChange(UUID memberId, MemberStatusChange change) {
        jdbc.sql("""
                        INSERT INTO member_status_changes (change_number, member_id, status, reason, changed_at)
                        VALUES (:number, :memberId, :status, :reason, :changedAt)
                        """)
                .param("number", counters.nextValue(CounterName.STATUS_CHANGE_NUMBER))
                .param("memberId", memberId)
                .param("status", change.status().name())
                .param("reason", change.reason())
                .param("changedAt", Timestamp.from(change.changedAt()))
                .update();
    }

    private void insertContactChange(UUID memberId, Instant changedAt) {
        jdbc.sql("INSERT INTO contact_changes (change_id, member_id, changed_at) VALUES (:id, :memberId, :at)")
                .param("id", Uuids.v7())
                .param("memberId", memberId)
                .param("at", Timestamp.from(changedAt))
                .update();
    }

    @Override
    public Optional<Member> findById(UUID memberId) {
        return members.findById(memberId).map(this::toDomain);
    }

    @Override
    public Optional<Member> findForUpdate(UUID memberId) {
        return members.findForUpdate(memberId).map(this::toDomain);
    }

    @Override
    public boolean existsByIdentityNumberBidx(String identityNumberBidx) {
        return members.existsByIdentityNumberBidx(identityNumberBidx);
    }

    @Override
    public MemberPage search(MemberSearch search) {
        Specification<MemberJpaEntity> filters = filters(search);
        Specification<MemberJpaEntity> window = filters.and(window(search));
        Sort sort = Sort.by(search.backward() ? Sort.Direction.DESC : Sort.Direction.ASC, NUMBER);
        // One extra row tells whether there is another page.
        List<MemberJpaEntity> rows = new ArrayList<>(members.findBy(
                window, query -> query.sortBy(sort).limit(search.size() + 1).all()));
        boolean more = rows.size() > search.size();
        if (more) {
            rows.removeLast();
        }
        if (search.backward()) {
            rows = new ArrayList<>(rows.reversed());
        }
        return new MemberPage(
                toDomain(rows),
                search.backward() ? search.before() != null : more,
                search.backward() ? more : search.after() != null,
                members.count(filters));
    }

    private static Specification<MemberJpaEntity> filters(MemberSearch search) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search.status() != null) {
                predicates.add(builder.equal(root.get("status"), search.status()));
            }
            if (search.bondType() != null) {
                predicates.add(builder.equal(root.get("bondType"), search.bondType()));
            }
            if (search.memberNumber() != null) {
                predicates.add(builder.equal(root.get(NUMBER), search.memberNumber()));
            }
            if (search.registeredFrom() != null) {
                predicates.add(
                        builder.greaterThanOrEqualTo(root.<Instant>get("registeredAt"), search.registeredFrom()));
            }
            if (search.registeredBefore() != null) {
                predicates.add(builder.lessThan(root.<Instant>get("registeredAt"), search.registeredBefore()));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Specification<MemberJpaEntity> window(MemberSearch search) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search.after() != null) {
                predicates.add(builder.greaterThan(root.<String>get(NUMBER), search.after()));
            }
            if (search.before() != null) {
                predicates.add(builder.lessThan(root.<String>get(NUMBER), search.before()));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Member toDomain(MemberJpaEntity entity) {
        return toDomain(List.of(entity)).getFirst();
    }

    private List<Member> toDomain(List<MemberJpaEntity> entities) {
        Map<UUID, Eligibility> byMember =
                eligibilities
                        .findAllById(entities.stream()
                                .map(MemberJpaEntity::getMemberId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(EligibilityJpaEntity::getMemberId, EligibilityJpaEntity::toDomain));
        Function<MemberJpaEntity, Member> map = entity -> entity.toDomain(byMember.get(entity.getMemberId()));
        return entities.stream().map(map).toList();
    }
}
