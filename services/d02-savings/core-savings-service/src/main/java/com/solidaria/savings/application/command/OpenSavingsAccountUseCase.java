package com.solidaria.savings.application.command;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to open a new savings account.
 * Deduplicates by (idempotencyKey, memberId), creates zero-balance account,
 * persists event + projection, and stages AccountOpened + AuditRecord in Outbox.
 *
 * <p>RF-03-01: Open savings account with idempotency.
 */
@Service
public class OpenSavingsAccountUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EventReplayRebuilder replay;

    public OpenSavingsAccountUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            EventReplayRebuilder replay) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.replay = replay;
    }

    /**
     * Input command for opening a savings account.
     */
    public record OpenAccountCommand(
            String idempotencyKey, String accountId, String memberId, String currencyCode, Instant openedAt) {}

    /**
     * Result of opening a savings account.
     */
    public record OpenAccountResult(String accountId, String memberId, String status, String message) {}

    @Transactional
    public OpenAccountResult execute(OpenAccountCommand command) {
        // Idempotency check
        if (idempotencyStore.exists(command.idempotencyKey())) {
            Optional<IdempotencyRecord> record = idempotencyStore.get(command.idempotencyKey());
            if (record.isPresent() && !record.get().isExpired(Instant.now())) {
                return new OpenAccountResult(
                        command.accountId(), command.memberId(), "DUPLICATE", "Request already processed");
            }
        }

        // Build account from event history if exists
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> priorEvents = eventStore.loadEvents(command.accountId());
        if (!priorEvents.isEmpty()) {
            account = replay.rebuild(priorEvents);
        }

        // Check account not already opened
        if (account.getStatus() == AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account already opened: " + command.accountId());
        }

        // Domain operation
        AccountOpenedEvent event = account.open(new com.solidaria.savings.domain.command.OpenAccountCommand(
                command.accountId(),
                command.memberId(),
                com.solidaria.savings.domain.MoneyCents.of(0),
                command.currencyCode(),
                command.openedAt()));

        account.apply(event);

        // Atomic commit
        List<DomainEvent> events = new ArrayList<>();
        events.add(event);

        eventStore.append(events);
        projection.saveProjection(account);

        IdempotencyRecord record = new IdempotencyRecord(
                command.idempotencyKey(),
                command.memberId(),
                "AccountOpened",
                "{\"accountId\":\"" + command.accountId() + "\",\"memberId\":\"" + command.memberId() + "\"}",
                Instant.now());
        idempotencyStore.save(command.idempotencyKey(), record);

        List<OutboxEvent> outboxEvents = new ArrayList<>();
        outboxEvents.add(new com.solidaria.savings.application.AccountOpenedDto(
                command.accountId(), command.memberId(), command.currencyCode(), command.openedAt()));
        outboxEvents.add(new com.solidaria.savings.application.AuditRecordDto(
                command.memberId(),
                "ACCOUNT_OPENED",
                command.accountId(),
                command.openedAt(),
                command.idempotencyKey()));
        outbox.publish(outboxEvents);

        return new OpenAccountResult(command.accountId(), command.memberId(), "ACTIVE", "Account opened successfully");
    }
}
