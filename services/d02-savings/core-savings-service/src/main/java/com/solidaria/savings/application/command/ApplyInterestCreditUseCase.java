package com.solidaria.savings.application.command;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.out.AccountEventStorePort;
import com.solidaria.savings.application.port.out.AccountProjectionPort;
import com.solidaria.savings.application.port.out.IdempotencyStorePort;
import com.solidaria.savings.application.port.out.OutboxPort;
import com.solidaria.savings.application.port.out.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to apply interest credit to an account.
 * Consumes InterestCreditCommand from MS-04 with commandId idempotency.
 * Credits rounded integer cents and updates total_deposits_control.
 *
 * <p>RF-03-01: Apply interest credit with idempotency.
 */
@Service
public class ApplyInterestCreditUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final TotalDepositsControlPort totalDeposits;
    private final EventReplayRebuilder replay;

    public ApplyInterestCreditUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            TotalDepositsControlPort totalDeposits,
            EventReplayRebuilder replay) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.totalDeposits = totalDeposits;
        this.replay = replay;
    }

    public record ApplyInterestCommand(
            String commandId,
            String accountId,
            String memberId,
            MoneyCents interestAmount,
            String currencyCode,
            Instant creditedAt) {}

    public record ApplyInterestResult(String commandId, String accountId, String status, String message) {}

    @Transactional
    public ApplyInterestResult execute(ApplyInterestCommand command) {
        // Idempotency check on commandId
        if (idempotencyStore.exists(command.commandId())) {
            Optional<IdempotencyRecord> record = idempotencyStore.get(command.commandId());
            if (record.isPresent() && !record.get().isExpired(Instant.now())) {
                return new ApplyInterestResult(
                        command.commandId(), command.accountId(), "DUPLICATE", "Request already processed");
            }
        }

        // Replay event history
        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> priorEvents = eventStore.loadEvents(command.accountId());
        if (!priorEvents.isEmpty()) {
            account = replay.rebuild(priorEvents);
        }

        // Domain operation
        InterestCreditedEvent event =
                account.applyInterest(new com.solidaria.savings.domain.command.ApplyInterestCommand(
                        command.accountId(),
                        command.memberId(),
                        command.interestAmount(),
                        command.currencyCode(),
                        command.creditedAt()));

        account.apply(event);

        // Adjust total deposits control (interest is a deposit)
        totalDeposits.adjustTotal(command.memberId(), command.interestAmount());

        // Atomic commit
        List<DomainEvent> events = new ArrayList<>();
        events.add(event);
        eventStore.append(events);
        projection.saveProjection(account);

        IdempotencyRecord record = new IdempotencyRecord(
                command.commandId(),
                command.memberId(),
                "InterestCredited",
                "{\"commandId\":\"" + command.commandId() + "\",\"accountId\":\"" + command.accountId() + "\"}",
                Instant.now());
        idempotencyStore.save(command.commandId(), record);

        List<OutboxEvent> outboxEvents = new ArrayList<>();
        outboxEvents.add(new com.solidaria.savings.application.MovementRecordedDto(
                event.accountId(),
                command.accountId(),
                command.memberId(),
                command.interestAmount(),
                command.currencyCode(),
                "INTEREST_CREDIT",
                command.commandId(),
                command.creditedAt()));
        outbox.publish(outboxEvents);

        return new ApplyInterestResult(
                command.commandId(), command.accountId(), "INTEREST_APPLIED", "Interest credited successfully");
    }
}
