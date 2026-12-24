package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credits the interest that MS-04 computed (RF-03-07). The {@code commandId} is the idempotency key: a redelivered
 * command returns the first outcome and credits nothing.
 */
@Service
public class ApplyInterestCreditUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EventReplayRebuilder replay;
    private final TotalDepositsControlPort totalDeposits;

    public ApplyInterestCreditUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            EventReplayRebuilder replay,
            TotalDepositsControlPort totalDeposits) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.replay = replay;
        this.totalDeposits = totalDeposits;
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
        Instant now = Instant.now();
        projection.lockForUpdate(command.accountId());

        Optional<StoredResponse> stored = CommandSupport.replay(
                idempotencyStore,
                command.commandId(),
                command.accountId(),
                command.interestAmount().cents(),
                now);
        if (stored.isPresent()) {
            return new ApplyInterestResult(
                    command.commandId(),
                    command.accountId(),
                    stored.get().status(),
                    stored.get().message());
        }

        SavingsAccount account = CommandSupport.load(projection, eventStore, replay, command.accountId());
        String memberId = command.memberId() != null ? command.memberId() : account.getMemberId();

        InterestCreditedEvent event = CommandSupport.domain(
                () -> account.applyInterest(new com.solidaria.savings.domain.command.ApplyInterestCommand(
                        command.accountId(),
                        memberId,
                        command.interestAmount(),
                        command.currencyCode(),
                        command.creditedAt())));
        account.apply(event);

        eventStore.append(List.of(event));
        projection.saveProjection(account);

        StoredResponse response = new StoredResponse(
                CommandSupport.movementId(command.commandId()),
                command.accountId(),
                "INTEREST_APPLIED",
                "Interest credited successfully",
                command.interestAmount().cents());
        CommandSupport.remember(idempotencyStore, command.commandId(), memberId, "InterestCredited", response, now);

        outbox.publish(List.<OutboxEvent>of(
                new MovementRecordedDto(
                        response.movementId(),
                        command.accountId(),
                        memberId,
                        command.interestAmount(),
                        command.currencyCode(),
                        "INTEREST_CREDIT",
                        command.commandId(),
                        command.creditedAt()),
                new AuditRecordDto(
                        memberId,
                        "INTEREST_CREDITED",
                        command.accountId(),
                        command.creditedAt(),
                        command.commandId())));

        // Last statement: the global row stays locked only until the commit
        totalDeposits.add(command.interestAmount().cents());

        return new ApplyInterestResult(
                command.commandId(), command.accountId(), "INTEREST_APPLIED", "Interest credited successfully");
    }
}
