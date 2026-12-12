package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.HoldRepository;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.domain.Hold;
import com.solidaria.savings.domain.HoldType;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Places a disbursement or collateral hold (ADR-016). A hold moves money from available to held; it is not a
 * movement of the ledger, so only an audit record is staged. The id of a collateral hold is the loan reference, which
 * is how {@code LoanClosed} finds it (RN-03-19).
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
        Instant now = Instant.now();
        projection.lockForUpdate(command.accountId());

        Optional<StoredResponse> stored = CommandSupport.replay(
                idempotencyStore,
                command.idempotencyKey(),
                command.accountId(),
                command.amount().cents(),
                now);
        if (stored.isPresent()) {
            return new PlaceHoldResult(
                    stored.get().movementId(),
                    stored.get().accountId(),
                    stored.get().status(),
                    stored.get().message());
        }

        SavingsAccount account = CommandSupport.load(eventStore, replay, command.accountId());
        if (account.getMemberId() != null && !account.getMemberId().equals(command.memberId())) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Account does not belong to the member");
        }

        HoldPlacedEvent event =
                CommandSupport.domain(() -> account.placeHold(new com.solidaria.savings.domain.command.PlaceHoldCommand(
                        command.accountId(),
                        command.memberId(),
                        command.holdId(),
                        command.type(),
                        command.amount(),
                        command.expiresAt(),
                        command.reasonCode(),
                        command.idempotencyKey(),
                        command.placedAt())));
        account.apply(event);

        holdRepository.save(
                new Hold(command.holdId(), command.accountId(), command.type(), command.amount(), command.expiresAt()));
        eventStore.append(List.of(event));
        projection.saveProjection(account);

        StoredResponse response = new StoredResponse(
                command.holdId(),
                command.accountId(),
                "HELD",
                "Hold placed successfully",
                command.amount().cents());
        CommandSupport.remember(
                idempotencyStore, command.idempotencyKey(), command.memberId(), "HoldPlaced", response, now);

        outbox.publish(List.<OutboxEvent>of(new AuditRecordDto(
                command.memberId(), "HOLD_PLACED", command.accountId(), command.placedAt(), command.idempotencyKey())));

        return new PlaceHoldResult(command.holdId(), command.accountId(), "HELD", "Hold placed successfully");
    }
}
