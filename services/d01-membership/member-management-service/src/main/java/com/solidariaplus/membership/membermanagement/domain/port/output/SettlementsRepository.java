package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SettlementsRepository {
    Settlement save(Settlement settlement);

    Optional<Settlement> findById(UUID settlementId);

    Optional<Settlement> findByMemberId(MemberId memberId);

    List<Settlement> findByMemberIdAndStatus(MemberId memberId, SettlementStatus status);
}
