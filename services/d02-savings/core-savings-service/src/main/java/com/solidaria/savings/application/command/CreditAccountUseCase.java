package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.LimitBreachPreventedDto;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator.LimitBreachDetected;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credits an account in one transaction: idempotency record, event, projection and outbox.
 *
 * <p>Checks N-03 and N-04 first; a breach commits only its LimitBreachPrevented event and rejects the credit.
 * RF-03-02, RF-03-04, ADR-023.
 */
@Service
public class CreditAccountUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EventReplayRebuilder replay;
    private final TotalDepositsControlPort totalDeposits;
    private final RegulatoryParameterPort parameters;
    private final PrudentialLimitEvaluator limits;

    public CreditAccountUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            EventReplayRebuilder replay,
            TotalDepositsControlPort totalDeposits,
            RegulatoryParameterPort parameters,
            PrudentialLimitEvaluator limits) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.replay = replay;
        this.totalDeposits = totalDeposits;
        this.parameters = parameters;
        this.limits = limits;
    }

    public record CreditAccountCommand(
            String idempotencyKey,
            String accountId,
            String memberId,
            MoneyCents amount,
            String currencyCode,
            String descriptionCode,
            Instant recordedAt) {}

    public record CreditAccountResult(String movementId, String accountId, String status, String message) {}

    // The rejection must still commit its LimitBreachPrevented event
    @Transactional(noRollbackFor = SavingsApplicationException.class)
    public CreditAccountResult execute(CreditAccountCommand command) {
        Instant now = Instant.now();
        // Serialize concurrent writers of the same account (ADR-008) before reading anything
        projection.lockForUpdate(command.accountId());

        Optional<StoredResponse> stored = CommandSupport.replay(
                idempotencyStore,
                command.idempotencyKey(),
                command.accountId(),
                command.amount().cents(),
                now);
        if (stored.isPresent()) {
            return toResult(stored.get());
        }

        SavingsAccount account = CommandSupport.load(projection, eventStore, replay, command.accountId());
        if (account.getMemberId() != null && !account.getMemberId().equals(command.memberId())) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Account does not belong to the member");
        }

        long balanceBefore = account.getBalanceCents().cents();
        // Checked first without the global lock, so a rejected credit never queues on it
        // Read once: only the total may be queried while the global row is locked
        RegulatoryParameterSet inForce = parameters.current();
        Optional<LimitBreachDetected> breach = breachOf(balanceBefore, command, totalDeposits.totalCents(), inForce);
        if (breach.isPresent()) {
            rejectBreach(command, breach.get(), now);
        }

        String movementId = CommandSupport.movementId(command.idempotencyKey());

        AccountCreditedEvent event = CommandSupport.domain(
                () -> account.credit(new com.solidaria.savings.domain.command.CreditAccountCommand(
                        command.accountId(),
                        command.memberId(),
                        command.amount(),
                        command.currencyCode(),
                        command.descriptionCode(),
                        command.idempotencyKey(),
                        command.recordedAt())));
        account.apply(event);

        eventStore.append(List.of(event));
        projection.saveProjection(account);

        StoredResponse response = new StoredResponse(
                movementId,
                command.accountId(),
                "CREDITED",
                "Account credited successfully",
                command.amount().cents());
        CommandSupport.remember(
                idempotencyStore, command.idempotencyKey(), command.memberId(), "MovementRecorded", response, now);

        outbox.publish(List.<OutboxEvent>of(
                new MovementRecordedDto(
                        movementId,
                        command.accountId(),
                        command.memberId(),
                        command.amount(),
                        command.currencyCode(),
                        command.descriptionCode(),
                        command.idempotencyKey(),
                        command.recordedAt()),
                new AuditRecordDto(
                        command.memberId(),
                        "ACCOUNT_CREDITED",
                        command.accountId(),
                        command.recordedAt(),
                        command.idempotencyKey())));

        // Last statements: every credit and debit queues on this row until the commit (ADR-010)
        long lockedTotal = totalDeposits.lockAndGetTotalCents();
        if (breachOf(balanceBefore, command, lockedTotal, inForce).isPresent()) {
            // The deposits changed since the first check: roll back, the retry rejects and records the breach
            throw new ConcurrencyFailureException("Total deposits changed during the credit");
        }
        totalDeposits.add(command.amount().cents());

        return toResult(response);
    }

    private Optional<LimitBreachDetected> breachOf(
            long balance, CreditAccountCommand command, long total, RegulatoryParameterSet inForce) {
        return limits.evaluateCredit(balance, command.amount().cents(), total, inForce)
                .breach();
    }

    private void rejectBreach(CreditAccountCommand command, LimitBreachDetected breach, Instant now) {
        outbox.publish(new LimitBreachPreventedDto(
                command.accountId(),
                breach.limit().name(),
                breach.attemptedBalanceCents(),
                breach.limitCents(),
                command.idempotencyKey(),
                now));
        throw new SavingsApplicationException(
                Kind.LIMIT_BREACH, "Credit rejected: " + breach.limit() + " limit would be exceeded");
    }

    private static CreditAccountResult toResult(StoredResponse stored) {
        return new CreditAccountResult(stored.movementId(), stored.accountId(), stored.status(), stored.message());
    }
}
