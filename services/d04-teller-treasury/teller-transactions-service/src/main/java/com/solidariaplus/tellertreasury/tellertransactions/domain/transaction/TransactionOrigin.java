package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import java.time.Instant;
import java.time.LocalDate;

/** Who recorded a transaction, for whom, where and when. */
public record TransactionOrigin(
        SessionId sessionId,
        String stationId,
        Subject teller,
        MemberId memberId,
        LocalDate businessDate,
        Instant createdAt) {}
