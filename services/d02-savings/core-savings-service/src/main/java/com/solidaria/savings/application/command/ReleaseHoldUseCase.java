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
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Releases a hold, either on request (gRPC) or automatically when the loan it guarantees is closed (Kafka
 * {@code LoanClosed}, RN-03-19). Both paths are idempotent: releasing a hold that is already released changes nothing.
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

    /** The loan was closed: its collateral hold, if any, goes back to the available balance. */
    public record LoanClosedCommand(String loanRef, String memberRef, Instant closedAt) {}

    @Transactional
    public ReleaseHoldResult execute(ReleaseHoldCommand command) {
        Instant now = Instant.now();
        projection.lockForUpdate(command.accountId());

        Optional<StoredResponse> stored =
                CommandSupport.replay(idempotencyStore, command.idempotencyKey(), command.accountId(), 0, now);
        if (stored.isPresent()) {
            return new ReleaseHoldResult(
                    stored.get().movementId(),
                    stored.get().accountId(),
                    stored.get().status(),
                    stored.get().message());
        }

        Hold hold = holdRepository
                .findById(command.holdId())
                .filter(found -> found.accountId().equals(command.accountId()))
                .orElseThrow(() ->
                        new SavingsApplicationException(Kind.HOLD_NOT_FOUND, "Hold not found: " + command.holdId()));
        if (hold.released()) {
            // Released by an earlier request: nothing to do, and the answer is the one of the first release
            return new ReleaseHoldResult(
                    command.holdId(), command.accountId(), "RELEASED", "Hold was already released");
        }

        SavingsAccount account = CommandSupport.load(eventStore, replay, command.accountId());
        HoldReleasedEvent event = CommandSupport.domain(
                () -> account.releaseHold(new com.solidaria.savings.domain.command.ReleaseHoldCommand(
                        command.accountId(),
                        command.memberId(),
                        command.holdId(),
                        command.idempotencyKey(),
                        command.releasedAt())));
        account.apply(event);

        holdRepository.save(hold.markAsReleased());
        eventStore.append(List.of(event));
        projection.saveProjection(account);

        StoredResponse response =
                new StoredResponse(command.holdId(), command.accountId(), "RELEASED", "Hold released successfully", 0);
        CommandSupport.remember(
                idempotencyStore, command.idempotencyKey(), command.memberId(), "HoldReleased", response, now);

        outbox.publish(List.<OutboxEvent>of(new AuditRecordDto(
                command.memberId(),
                "HOLD_RELEASED",
                command.accountId(),
                command.releasedAt(),
                command.idempotencyKey())));

        return new ReleaseHoldResult(command.holdId(), command.accountId(), "RELEASED", "Hold released successfully");
    }

    /**
     * Handles {@code LoanClosed}. A redelivery, or a loan without collateral, finds nothing to release and returns
     * {@code NOTHING_TO_RELEASE}.
     */
    @Transactional
    public ReleaseHoldResult releaseCollateralOfClosedLoan(LoanClosedCommand command) {
        Optional<Hold> hold = holdRepository.findActiveCollateralByLoan(command.loanRef());
        if (hold.isEmpty()) {
            return new ReleaseHoldResult(command.loanRef(), null, "NOTHING_TO_RELEASE", "No active collateral hold");
        }
        return execute(new ReleaseHoldCommand(
                "loan-closed:" + command.loanRef(),
                hold.get().accountId(),
                command.memberRef(),
                hold.get().holdId(),
                command.closedAt()));
    }
}
