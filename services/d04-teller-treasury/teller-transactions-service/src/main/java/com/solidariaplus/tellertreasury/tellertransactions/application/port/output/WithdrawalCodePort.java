package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeChallenge;
import java.time.Instant;
import java.util.Optional;

/** Valkey store of one-time codes and lockouts. */
public interface WithdrawalCodePort {

    void save(MemberId memberId, CodeChallenge challenge);

    Optional<CodeChallenge> find(MemberId memberId);

    void delete(MemberId memberId);

    void lock(MemberId memberId, Instant until);

    Optional<Instant> lockedUntil(MemberId memberId);
}
