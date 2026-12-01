package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "eligibility")
public class EligibilityJpaEntity {
    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /** Domain version published in EligibilityChanged; not a JPA lock version. */
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "can_transact", nullable = false)
    private boolean canTransact;

    @Column(name = "can_apply_for_credit", nullable = false)
    private boolean canApplyForCredit;

    @Column(name = "can_vote", nullable = false)
    private boolean canVote;

    @BatchSize(size = 100)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "eligibility_restrictions", joinColumns = @JoinColumn(name = "member_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "restriction", nullable = false, length = 30)
    private Set<Restriction> restrictions = new HashSet<>();

    @Column(name = "effective_at", nullable = false)
    private Instant effectiveAt;

    protected EligibilityJpaEntity() {}

    public EligibilityJpaEntity(UUID memberId) {
        this.memberId = memberId;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public void copyFrom(Eligibility eligibility) {
        version = eligibility.version();
        canTransact = eligibility.canTransact();
        canApplyForCredit = eligibility.canApplyForCredit();
        canVote = eligibility.canVote();
        restrictions.retainAll(eligibility.restrictions());
        restrictions.addAll(eligibility.restrictions());
        effectiveAt = eligibility.effectiveAt();
    }

    public Eligibility toDomain() {
        List<Restriction> ordered = restrictions.stream().sorted().toList();
        return new Eligibility(version, canTransact, canApplyForCredit, canVote, ordered, effectiveAt);
    }
}
