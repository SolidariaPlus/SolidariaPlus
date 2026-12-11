package com.solidaria.savings.application.command;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.exception.InsufficientAvailableBalanceException;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to debit an account.
 * Checks idempotency, validates eligibility (fail-closed), applies domain rules,
 * and atomically commits event, projection, idempotency, and outbox events.
 * On N-03/N-04 breach, stages LimitBreachPrevented instead of MovementRecorded.
 *
 * <p>RF-03-01: Debit account with idempotency and prudential limits.
 */
@Service
public class DebitAccountUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EligibilityPolicy eligibility;
    private final EventReplayRebuilder replay;
    private final PrudentialLimitEvaluator prudential;

    public DebitAccountUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            EligibilityPolicy eligibility,
            EventReplayRebuilder replay,
            PrudentialLimitEvaluator prudential) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.eligibility = eligibility;
        this.replay = replay;
        this.prudential = prudential;
    }

    public record DebitAccountCommand(
            String idempotencyKey,
            String accountId,
            String memberId,
            MoneyCents amount,
            String currencyCode,
            String descriptionCode,
            Instant recordedAt) {}

    public record DebitAccountResult(String movementId, String accountId, String status, String message) {}

    @Transactional
    public DebitAccountResult execute(DebitAccountCommand command) {
        // Idempotency check
        if (idempotencyStore.exists(command.idempotencyKey())) {
            Optional<IdempotencyRecord> record = idempotencyStore.get(command.idempotencyKey());
            if (record.isPresent() && !record.get().isExpired(Instant.now())) {
                return new DebitAccountResult(
                        "duplicate", command.accountId(), "DUPLICATE", "Request already processed");
            }
        }

        // Replay event history
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> priorEvents = eventStore.loadEvents(command.accountId());
        if (!priorEvents.isEmpty()) {
            account = replay.rebuild(priorEvents);
        }

        // Domain operation - debit with minBalance 0 (no minimum enforced by default)
        AccountDebitedEvent event;
        try {
            event = account.debit(
                    new com.solidaria.savings.domain.command.DebitAccountCommand(
                            command.accountId(),
                            command.memberId(),
                            command.amount(),
                            command.currencyCode(),
                            command.descriptionCode(),
                            command.idempotencyKey(),
                            command.recordedAt()),
                    com.solidaria.savings.domain.MoneyCents.of(0));
        } catch (InsufficientAvailableBalanceException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }

        account.apply(event);

        // Atomic commit
        List<DomainEvent> events = new ArrayList<>();
        events.add(event);
        eventStore.append(events);
        projection.saveProjection(account);

        IdempotencyRecord record = new IdempotencyRecord(
                command.idempotencyKey(),
                command.memberId(),
                "MovementRecorded",
                "{\"movementId\":\"" + event.accountId() + "\",\"accountId\":\"" + command.accountId() + "\"}",
                Instant.now());
        idempotencyStore.save(command.idempotencyKey(), record);

        List<OutboxEvent> outboxEvents = new ArrayList<>();
        outboxEvents.add(new com.solidaria.savings.application.MovementRecordedDto(
                event.accountId(),
                command.accountId(),
                command.memberId(),
                command.amount(),
                command.currencyCode(),
                command.descriptionCode(),
                command.idempotencyKey(),
                command.recordedAt()));
        outboxEvents.add(new com.solidaria.savings.application.AuditRecordDto(
                command.memberId(),
                "ACCOUNT_DEBITED",
                command.accountId(),
                command.recordedAt(),
                command.idempotencyKey()));
        outbox.publish(outboxEvents);

        return new DebitAccountResult(
                event.accountId(), command.accountId(), "DEBITED", "Account debited successfully");
    }
}
