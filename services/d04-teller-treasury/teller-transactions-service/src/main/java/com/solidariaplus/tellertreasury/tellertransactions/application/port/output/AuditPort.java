package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import java.time.Instant;

/** Audit records for MS-15. */
public interface AuditPort {

    record Entry(String action, MemberId memberId, String actor, String actorRole, String outcome, Instant at) {}

    void record(Entry entry);
}
