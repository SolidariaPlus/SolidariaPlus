package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.IssueWithdrawalCodeUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.AuditPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.WithdrawalCodePort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeAttempt;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeChallenge;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalCode;
import java.time.Clock;
import java.time.Instant;
import java.util.random.RandomGenerator;

/** Issues and consumes one-time codes (RF-08-03, ADR-025). */
public final class WithdrawalCodeService implements IssueWithdrawalCodeUseCase {

    private final UnitOfWorkPort unitOfWork;
    private final WithdrawalCodePort codes;
    private final HmacPort hmac;
    private final AuditPort audit;
    private final TellerSettings settings;
    private final RandomGenerator random;
    private final Clock clock;

    public WithdrawalCodeService(
            UnitOfWorkPort unitOfWork,
            WithdrawalCodePort codes,
            HmacPort hmac,
            AuditPort audit,
            TellerSettings settings,
            RandomGenerator random,
            Clock clock) {
        this.unitOfWork = unitOfWork;
        this.codes = codes;
        this.hmac = hmac;
        this.audit = audit;
        this.settings = settings;
        this.random = random;
        this.clock = clock;
    }

    @Override
    public IssuedCode issue(MemberId memberId) {
        ensureNotLocked(memberId);
        WithdrawalCode code = WithdrawalCode.generate(random);
        CodeChallenge challenge = CodeChallenge.issue(sign(memberId, code), clock.instant());
        codes.save(memberId, challenge);
        return new IssuedCode(code, challenge.expiresAt());
    }

    void consume(MemberId memberId, WithdrawalCode code, Subject teller) {
        ensureNotLocked(memberId);
        byte[] candidate = sign(memberId, code);
        CodeAttempt attempt = codes.attempt(
                        memberId, challenge -> challenge.attempt(candidate, clock.instant(), settings.lockout()))
                .orElseThrow(WithdrawalCodeService::invalid);
        attempt.lockedUntil().ifPresent(until -> lock(memberId, until, teller));
        if (attempt.outcome() != CodeAttempt.Outcome.VERIFIED) {
            throw invalid();
        }
    }

    private void lock(MemberId memberId, Instant until, Subject teller) {
        codes.lock(memberId, until);
        unitOfWork.run(() -> audit.record(new AuditPort.Entry(
                "WITHDRAWAL_CODE_LOCKED", memberId, teller.value(), "TELLER", "DENIED", clock.instant())));
    }

    private void ensureNotLocked(MemberId memberId) {
        if (codes.lockedUntil(memberId).filter(clock.instant()::isBefore).isPresent()) {
            throw new DomainException(DomainException.Code.RATE_LIMITED, "Withdrawal codes are blocked");
        }
    }

    private byte[] sign(MemberId memberId, WithdrawalCode code) {
        return hmac.sign(HmacPort.Key.WITHDRAWAL_CODE, code.signedContent(memberId));
    }

    private static DomainException invalid() {
        return new DomainException(
                DomainException.Code.TELLER_WITHDRAWAL_CODE_INVALID, "Invalid or expired withdrawal code");
    }
}
