package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeAttempt;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeChallenge;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Function;

/** Valkey store of one-time codes and lockouts. */
public interface WithdrawalCodePort {

    void save(MemberId memberId, CodeChallenge challenge);

    /** Reads, applies the try and stores or deletes the code in one atomic step. */
    Optional<CodeAttempt> attempt(MemberId memberId, Function<CodeChallenge, CodeAttempt> attempt);

    void lock(MemberId memberId, Instant until);

    Optional<Instant> lockedUntil(MemberId memberId);
}
