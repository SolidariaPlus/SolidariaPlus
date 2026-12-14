package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.CommandSupport;
import com.solidaria.savings.application.MovementRecordedDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.StoredResponse;
import com.solidaria.savings.application.exception.SavingsApplicationException;
import com.solidaria.savings.application.exception.SavingsApplicationException.Kind;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Credits an account in one transaction: idempotency record, event, projection and outbox.
 *
 * <p>RF-03-02, ADR-023.
 */
@Service
public class CreditAccountUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EventReplayRebuilder replay;

    public CreditAccountUseCase(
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

    public record CreditAccountCommand(
            String idempotencyKey,
            String accountId,
            String memberId,
            MoneyCents amount,
            String currencyCode,
            String descriptionCode,
            Instant recordedAt) {}

    public record CreditAccountResult(String movementId, String accountId, String status, String message) {}

    @Transactional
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

        SavingsAccount account = CommandSupport.load(eventStore, replay, command.accountId());
        if (account.getMemberId() != null && !account.getMemberId().equals(command.memberId())) {
            throw new SavingsApplicationException(Kind.VALIDATION_FAILED, "Account does not belong to the member");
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

        return toResult(response);
    }

    private static CreditAccountResult toResult(StoredResponse stored) {
        return new CreditAccountResult(stored.movementId(), stored.accountId(), stored.status(), stored.message());
    }
}
