package com.solidariaplus.savings.interestandcontributions.application.port.output;

import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Dues, unique by member, type and period. */
public interface DuePort {

    /** False when the member already has that due. */
    boolean saveIfAbsent(UUID runId, Due due);

    /** Locked until the end of the transaction, so that two payments do not settle the same due. */
    List<Due> findByMemberForUpdate(UUID memberId);

    List<Due> findOutstanding(UUID memberId);

    void updateOutstanding(Due due);

    /** Members after {@code afterMemberId} with an unpaid due dated before {@code date}, ordered by id. */
    List<UUID> membersWithUnpaidDuesBefore(LocalDate date, UUID afterMemberId, int size);
}
