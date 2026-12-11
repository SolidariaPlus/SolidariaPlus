package com.solidaria.savings.application.command;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.HoldRepository;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.exception.HoldAlreadyReleasedException;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to release a hold from an account.
 * Supports automatic collateral release on LoanClosed (RN-03-19).
 *
 * <p>RF-03-01: Release hold with idempotency and double-release prevention.
 */
@Service
public class ReleaseHoldUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final HoldRepository holdRepository;
    private final EventReplayRebuilder replay;

    public ReleaseHoldUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            HoldRepository holdRepository,
            EventReplayRebuilder replay) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.holdRepository = holdRepository;
        this.replay = replay;
    }

    public record ReleaseHoldCommand(
            String idempotencyKey, String accountId, String memberId, String holdId, Instant releasedAt) {}

    public record ReleaseHoldResult(String holdId, String accountId, String status, String message) {}

    @Transactional
    public ReleaseHoldResult execute(ReleaseHoldCommand command) {
        // Idempotency check
        if (idempotencyStore.exists(command.idempotencyKey())) {
            Optional<IdempotencyRecord> record = idempotencyStore.get(command.idempotencyKey());
            if (record.isPresent() && !record.get().isExpired(Instant.now())) {
                return new ReleaseHoldResult(
                        command.holdId(), command.accountId(), "DUPLICATE", "Request already processed");
            }
        }

        // Replay event history
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> priorEvents = eventStore.loadEvents(command.accountId());
        if (!priorEvents.isEmpty()) {
            account = replay.rebuild(priorEvents);
        }

        // Check hold exists and not already released
        Optional<Hold> existingHold = holdRepository.findById(command.holdId());
        if (existingHold.isEmpty()) {
            throw new IllegalArgumentException("Hold not found: " + command.holdId());
        }
        if (existingHold.get().released()) {
            throw new HoldAlreadyReleasedException(command.holdId());
        }

        // Domain operation
        HoldReleasedEvent event = account.releaseHold(new com.solidaria.savings.domain.command.ReleaseHoldCommand(
                command.accountId(),
                command.memberId(),
                command.holdId(),
                command.idempotencyKey(),
                command.releasedAt()));

        account.apply(event);

        // Mark hold as released in repository
        Hold releasedHold = existingHold.get().markAsReleased();
        holdRepository.save(releasedHold);

        // Atomic commit
        List<DomainEvent> events = new ArrayList<>();
        events.add(event);
        eventStore.append(events);
        projection.saveProjection(account);

        IdempotencyRecord record = new IdempotencyRecord(
                command.idempotencyKey(),
                command.memberId(),
                "HoldReleased",
                "{\"holdId\":\"" + command.holdId() + "\",\"accountId\":\"" + command.accountId() + "\"}",
                Instant.now());
        idempotencyStore.save(command.idempotencyKey(), record);

        List<OutboxEvent> outboxEvents = new ArrayList<>();
        outboxEvents.add(new com.solidaria.savings.application.MovementRecordedDto(
                command.holdId(),
                command.accountId(),
                command.memberId(),
                existingHold.get().amount(),
                "USD",
                "HOLD_RELEASE",
                command.idempotencyKey(),
                command.releasedAt()));
        outboxEvents.add(new com.solidaria.savings.application.AuditRecordDto(
                command.memberId(),
                "HOLD_RELEASED",
                command.accountId(),
                command.releasedAt(),
                command.idempotencyKey()));
        outbox.publish(outboxEvents);

        return new ReleaseHoldResult(command.holdId(), command.accountId(), "RELEASED", "Hold released successfully");
    }
}
