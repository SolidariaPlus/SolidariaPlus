package com.solidaria.savings.application.command;

import com.solidaria.savings.application.AccountOpenedDto;
import com.solidaria.savings.application.AuditRecordDto;
import com.solidaria.savings.application.OutboxEvent;
import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.application.port.output.OutboxPort;
import com.solidaria.savings.application.port.output.ProcessedEventPort;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens the zero-balance savings account of an admitted member (RF-03-01), driven by {@code MemberAdmitted}. The
 * event is deduplicated by {@code (eventId, memberId)} and a member has one account, so any redelivery is a no-op.
 */
@Service
public class OpenSavingsAccountUseCase {

    private final ProcessedEventPort processedEvents;
    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final OutboxPort outbox;

    public OpenSavingsAccountUseCase(
            ProcessedEventPort processedEvents,
            AccountEventStorePort eventStore,
            AccountProjectionPort projection,
            OutboxPort outbox) {
        this.processedEvents = processedEvents;
        this.eventStore = eventStore;
        this.projection = projection;
        this.outbox = outbox;
    }

    /** {@code eventId} is the id of the {@code MemberAdmitted} event that triggered the opening. */
    public record OpenAccountCommand(String eventId, String memberId, String currencyCode, Instant openedAt) {}

    public record OpenAccountResult(String accountId, String memberId, String status, String message) {}

    /** The account of a member has a stable id, so every pod and every retry names the same account. */
    public static String accountIdOf(String memberId) {
        return UUID.nameUUIDFromBytes(("account:" + memberId).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    @Transactional
    public OpenAccountResult execute(OpenAccountCommand command) {
        String accountId = accountIdOf(command.memberId());
        if (!processedEvents.markProcessed(command.eventId() + ":" + command.memberId())) {
            return new OpenAccountResult(accountId, command.memberId(), "DUPLICATE", "Event already processed");
        }
        if (projection.findByMemberId(command.memberId()).isPresent()) {
            return new OpenAccountResult(accountId, command.memberId(), "ACTIVE", "Account already opened");
        }

        SavingsAccount account = new SavingsAccount();
        AccountOpenedEvent event = account.open(new com.solidaria.savings.domain.command.OpenAccountCommand(
                accountId, command.memberId(), MoneyCents.of(0), command.currencyCode(), command.openedAt()));
        account.apply(event);

        eventStore.append(List.of(event));
        projection.saveProjection(account);

        outbox.publish(List.<OutboxEvent>of(
                new AccountOpenedDto(accountId, command.memberId(), command.currencyCode(), command.openedAt()),
                new AuditRecordDto(
                        command.memberId(), "ACCOUNT_OPENED", accountId, command.openedAt(), command.eventId())));

        return new OpenAccountResult(accountId, command.memberId(), "ACTIVE", "Account opened successfully");
    }
}
