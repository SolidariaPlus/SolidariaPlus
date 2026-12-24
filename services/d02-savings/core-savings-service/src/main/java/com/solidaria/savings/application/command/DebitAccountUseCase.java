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
import com.solidaria.savings.application.port.output.EligibilityReplicaPort;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.application.port.output.TotalDepositsControlPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Debits an account in one transaction. Eligibility is checked first and fails closed: no replica row, a member that
 * cannot transact or a stale heartbeat rejects the debit.
 *
 * <p>RF-03-03, ADR-023.
 */
@Service
public class DebitAccountUseCase {

    private final IdempotencyStorePort idempotencyStore;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;
    private final EligibilityPolicy eligibility;
    private final EligibilityReplicaPort eligibilityReplica;
    private final EventReplayRebuilder replay;
    private final TotalDepositsControlPort totalDeposits;
    private final RegulatoryParameterPort parameters;

    public DebitAccountUseCase(
            IdempotencyStorePort idempotencyStore,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox,
            EligibilityPolicy eligibility,
            EligibilityReplicaPort eligibilityReplica,
            EventReplayRebuilder replay,
            TotalDepositsControlPort totalDeposits,
            RegulatoryParameterPort parameters) {
        this.idempotencyStore = idempotencyStore;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
        this.eligibility = eligibility;
        this.eligibilityReplica = eligibilityReplica;
        this.replay = replay;
        this.totalDeposits = totalDeposits;
        this.parameters = parameters;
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

        if (!eligibility.canDebit(
                eligibilityReplica.readSnapshot(command.memberId()),
                eligibilityReplica.lastHeartbeat(command.memberId()).orElse(null),
                now)) {
            throw new SavingsApplicationException(
                    Kind.MEMBER_NOT_ELIGIBLE, "Member is not eligible to transact: " + command.memberId());
        }

        // RN-02-06: the available balance must stay at or above the minimum balance
        if (account.getAvailableCents().cents() - command.amount().cents()
                < parameters.current().minBalanceCents()) {
            throw new SavingsApplicationException(
                    Kind.INSUFFICIENT_FUNDS, "Debit would leave the account below the minimum balance");
        }

        String movementId = CommandSupport.movementId(command.idempotencyKey());

        AccountDebitedEvent event =
                CommandSupport.domain(() -> account.debit(new com.solidaria.savings.domain.command.DebitAccountCommand(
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
                "DEBITED",
                "Account debited successfully",
                command.amount().cents());
        CommandSupport.remember(
                idempotencyStore, command.idempotencyKey(), command.memberId(), "MovementRecorded", response, now);

        outbox.publish(List.<OutboxEvent>of(
                new MovementRecordedDto(
                        movementId,
                        command.accountId(),
                        command.memberId(),
                        command.amount().negate(),
                        command.currencyCode(),
                        command.descriptionCode(),
                        command.idempotencyKey(),
                        command.recordedAt()),
                new AuditRecordDto(
                        command.memberId(),
                        "ACCOUNT_DEBITED",
                        command.accountId(),
                        command.recordedAt(),
                        command.idempotencyKey())));

        // Last statement: the global row stays locked only until the commit
        totalDeposits.add(-command.amount().cents());

        return toResult(response);
    }

    private static DebitAccountResult toResult(StoredResponse stored) {
        return new DebitAccountResult(stored.movementId(), stored.accountId(), stored.status(), stored.message());
    }
}
