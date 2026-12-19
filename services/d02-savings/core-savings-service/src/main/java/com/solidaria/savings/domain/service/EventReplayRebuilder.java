package com.solidaria.savings.domain.service;

import com.solidaria.savings.domain.SavingsAccount;
import com.solidaria.savings.domain.event.DomainEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Reconstructs a SavingsAccount aggregate state from an ordered sequence of
 * domain events. Replay is deterministic: the same event sequence produces
 * an identical account state down to the exact cent.
 *
 * <p>RNF-03-03: Reconstructs account state from ordered events.
 */
public class EventReplayRebuilder {

    /**
     * Replays the given events in order against a new SavingsAccount instance.
     *
     * @param events the ordered list of domain events
     * @return the reconstructed SavingsAccount
     * @throws NullPointerException if events is null
     */
    public SavingsAccount rebuild(List<DomainEvent> events) {
        if (events == null) {
            throw new NullPointerException("Event list must not be null");
        }

        SavingsAccount account = new SavingsAccount();
        List<DomainEvent> ordered = new ArrayList<>(events);

        for (DomainEvent event : ordered) {
            account.apply(event);
        }

        return account;
    }
}
