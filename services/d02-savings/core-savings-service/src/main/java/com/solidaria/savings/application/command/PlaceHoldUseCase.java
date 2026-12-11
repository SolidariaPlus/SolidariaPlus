package com.solidaria.savings.application.command;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.HoldRepository;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to place a hold on an account.
 * Supports gRPC disbursement/collateral holds (ADR-016).
 *
 * <p>RF-03-01: Place hold with idempotency.
 */
@Service
public class PlaceHoldUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final HoldRepository holdRepository;
    private final EventReplayRebuilder replay;

    public PlaceHoldUseCase(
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

    public record PlaceHoldCommand(
            String idempotencyKey,
            String accountId,
            String memberId,
            String holdId,
            HoldType type,
            MoneyCents amount,
            Instant expiresAt,
            String reasonCode,
            Instant placedAt) {}

    public record PlaceHoldResult(String holdId, String accountId, String status, String message) {}

    @Transactional
    public PlaceHoldResult execute(PlaceHoldCommand command) {
        // Idempotency check
        if (idempotencyStore.exists(command.idempotencyKey())) {
            Optional<IdempotencyRecord> record = idempotencyStore.get(command.idempotencyKey());
            if (record.isPresent() && !record.get().isExpired(Instant.now())) {
                return new PlaceHoldResult(
                        command.holdId(), command.accountId(), "DUPLICATE", "Request already processed");
            }
        }

        // Replay event history
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> priorEvents = eventStore.loadEvents(command.accountId());
        if (!priorEvents.isEmpty()) {
            account = replay.rebuild(priorEvents);
        }

        // Domain operation
        HoldPlacedEvent event = account.placeHold(new com.solidaria.savings.domain.command.PlaceHoldCommand(
                command.accountId(),
                command.memberId(),
                command.holdId(),
                command.type(),
                command.amount(),
                command.expiresAt(),
                command.reasonCode(),
                command.idempotencyKey(),
                command.placedAt()));

        account.apply(event);

        // Persist hold
        Hold hold =
                new Hold(command.holdId(), command.accountId(), command.type(), command.amount(), command.expiresAt());
        holdRepository.save(hold);

        // Atomic commit
        List<DomainEvent> events = new ArrayList<>();
        events.add(event);
        eventStore.append(events);
        projection.saveProjection(account);

        IdempotencyRecord record = new IdempotencyRecord(
                command.idempotencyKey(),
                command.memberId(),
                "HoldPlaced",
                "{\"holdId\":\"" + command.holdId() + "\",\"accountId\":\"" + command.accountId() + "\"}",
                Instant.now());
        idempotencyStore.save(command.idempotencyKey(), record);

        List<OutboxEvent> outboxEvents = new ArrayList<>();
        outboxEvents.add(new com.solidaria.savings.application.MovementRecordedDto(
                command.holdId(),
                command.accountId(),
                command.memberId(),
                command.amount(),
                "USD",
                command.reasonCode(),
                command.idempotencyKey(),
                command.placedAt()));
        outboxEvents.add(new com.solidaria.savings.application.AuditRecordDto(
                command.memberId(), "HOLD_PLACED", command.accountId(), command.placedAt(), command.idempotencyKey()));
        outbox.publish(outboxEvents);

        return new PlaceHoldResult(command.holdId(), command.accountId(), "HELD", "Hold placed successfully");
    }
}
