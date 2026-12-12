package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.model.EndType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.SettlementsRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Voluntary withdrawal with dual control (RF-01-14, RF-01-15). Position and obligations are entered
 * by the requester until the services that own them exist.
 */
@Service
@Transactional
public class WithdrawalService {
    private final MemberChanges changes;
    private final SettlementsRepository settlements;
    private final EventPublisherPort events;
    private final AuditTrail audit;
    private final Clock clock;

    public WithdrawalService(
            MemberChanges changes,
            SettlementsRepository settlements,
            EventPublisherPort events,
            AuditTrail audit,
            Clock clock) {
        this.changes = changes;
        this.settlements = settlements;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public Settlement request(UUID memberId, long positionCents, long obligationsCents, UUID requestedBy) {
        Instant now = clock.instant();
        // The member row stays locked, so two requests cannot both find no settlement in progress.
        Member member = changes.load(memberId);
        Settlement settlement = Settlement.request(memberId, positionCents, obligationsCents, requestedBy, now);
        member.startSettlement(now);
        changes.saveWithEligibility(member);
        settlements.insert(settlement);
        return settlement;
    }

    public Settlement authorize(UUID settlementId, UUID authorizer) {
        Instant now = clock.instant();
        Settlement settlement = settlements
                .findForUpdate(settlementId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND))
                .authorize(authorizer, now);
        Member member = changes.load(settlement.memberId());
        member.withdraw(now);
        settlements.updateAuthorization(settlement);
        events.publish(new MembershipEnded(member.memberId(), EndType.WITHDRAWN, null, now));
        audit.settlement("MEMBER_WITHDREW", member.memberId(), settlement.netCents());
        changes.saveWithEligibility(member);
        return settlement;
    }
}
