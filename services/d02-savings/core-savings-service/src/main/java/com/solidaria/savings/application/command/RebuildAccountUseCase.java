package com.solidaria.savings.application.command;

import com.solidaria.savings.application.port.output.AccountEventStorePort;
import com.solidaria.savings.application.port.output.AccountProjectionPort;
import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use case to rebuild account projection from event store.
 * Replays savings_account_events in sequence order to verify or repair
 * the read projection.
 *
 * <p>ACT-04: Restricted - admin only.
 * <p>RF-03-12: Event sourcing replay.
 */
@Service
public class RebuildAccountUseCase {

    private final AccountEventStorePort eventStore;
    private final AccountProjectionPort projection;
    private final EventReplayRebuilder replay;

    public RebuildAccountUseCase(
            AccountEventStorePort eventStore, AccountProjectionPort projection, EventReplayRebuilder replay) {
        this.eventStore = eventStore;
        this.projection = projection;
        this.replay = replay;
    }

    public record RebuildAccountCommand(String accountId) {}

    public record RebuildAccountResult(String accountId, int version, String status, boolean rebuilt) {}

    // Writes the rebuilt projection, so it cannot be read-only; the lock keeps writers out while it replays.
    @Transactional
    public RebuildAccountResult execute(RebuildAccountCommand command) {
        projection.lockForUpdate(command.accountId());
        List<DomainEvent> events = eventStore.loadEvents(command.accountId());

        if (events.isEmpty()) {
            return new RebuildAccountResult(command.accountId(), 0, "NOT_FOUND", false);
        }

        SavingsAccount rebuilt = replay.rebuild(events);

        // Save corrected projection
        projection.saveProjection(rebuilt);

        return new RebuildAccountResult(
                command.accountId(), rebuilt.getVersion(), rebuilt.getStatus().name(), true);
    }
}
