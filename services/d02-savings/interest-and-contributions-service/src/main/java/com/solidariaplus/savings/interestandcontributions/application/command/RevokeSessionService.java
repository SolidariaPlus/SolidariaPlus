package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Keeps a revocation for the lifetime of the longest access token, as MS-03 does. */
public class RevokeSessionService implements RevokeSessionUseCase {

    static final Duration TTL = Duration.ofMinutes(10);

    private final RevokedSessionPort sessions;
    private final TransactionPort transactions;
    private final Clock clock;

    public RevokeSessionService(RevokedSessionPort sessions, TransactionPort transactions, Clock clock) {
        this.sessions = sessions;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public void revoke(Command command) {
        Instant now = clock.instant();
        Instant revokedAt = command.revokedAt() == null ? now : command.revokedAt();
        Instant expiry = revokedAt.plus(TTL);
        if (!expiry.isAfter(now)) {
            return;
        }
        transactions.run(() -> {
            if (command.sessionId() != null) {
                sessions.save(command.sessionId(), expiry);
            } else {
                sessions.saveSubject(command.subject(), revokedAt, expiry);
            }
        });
    }
}
