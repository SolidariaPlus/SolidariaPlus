package com.solidaria.savings.domain;

import com.solidaria.savings.domain.command.ApplyInterestCommand;
import com.solidaria.savings.domain.command.CreditAccountCommand;
import com.solidaria.savings.domain.command.DebitAccountCommand;
import com.solidaria.savings.domain.command.OpenAccountCommand;
import com.solidaria.savings.domain.command.PlaceHoldCommand;
import com.solidaria.savings.domain.command.ReleaseHoldCommand;
import com.solidaria.savings.domain.event.AccountCreditedEvent;
import com.solidaria.savings.domain.event.AccountDebitedEvent;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import com.solidaria.savings.domain.event.HoldPlacedEvent;
import com.solidaria.savings.domain.event.HoldReleasedEvent;
import com.solidaria.savings.domain.event.InterestCreditedEvent;
import com.solidaria.savings.domain.exception.AccountAlreadyOpenedException;
import com.solidaria.savings.domain.exception.HoldAlreadyReleasedException;
import com.solidaria.savings.domain.exception.HoldNotFoundException;
import com.solidaria.savings.domain.exception.InsufficientAvailableBalanceException;
import com.solidaria.savings.domain.exception.InvalidAccountStateException;
import com.solidaria.savings.domain.exception.NegativeBalanceException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregate root for a savings account.
 * Manages balance, holds, and state transitions through domain events.
 *
 * <p>Zero framework imports: pure domain class with no Spring, JPA, or transport dependencies.
 *
 * <p>RF-03-12: State transitions via apply(DomainEvent) replay handlers.
 * RN-02-01: Single account per member.
 * RNF-03-06: Non-negative balance invariant.
 * RN-02-06: Available balance respects minimum on debits.
 * RN-02-05: No double-release of holds.
 */
public class SavingsAccount {

    private String accountId;
    private String memberId;
    private MoneyCents balanceCents;
    private MoneyCents heldCents;
    private MoneyCents availableCents;
    private int version;
    private AccountStatus status;
    private final Map<String, Hold> holds;

    public SavingsAccount() {
        this.balanceCents = MoneyCents.of(0);
        this.heldCents = MoneyCents.of(0);
        this.availableCents = MoneyCents.of(0);
        this.version = 0;
        this.status = AccountStatus.PENDING;
        this.holds = new LinkedHashMap<>();
    }

    /** Current state as stored by the projection; equivalent to replaying the stream up to {@code version}. */
    public static SavingsAccount restore(
            String accountId,
            String memberId,
            MoneyCents balance,
            MoneyCents held,
            AccountStatus status,
            int version,
            List<Hold> holds) {
        SavingsAccount account = new SavingsAccount();
        account.accountId = accountId;
        account.memberId = memberId;
        account.balanceCents = balance;
        account.heldCents = held;
        account.availableCents = balance.subtract(held);
        account.status = status;
        account.version = version;
        holds.forEach(hold -> account.holds.put(hold.holdId(), hold));
        return account;
    }

    // --- Getters ---

    public String getAccountId() {
        return accountId;
    }

    public String getMemberId() {
        return memberId;
    }

    public MoneyCents getBalanceCents() {
        return balanceCents;
    }

    public MoneyCents getHeldCents() {
        return heldCents;
    }

    public MoneyCents getAvailableCents() {
        return availableCents;
    }

    public int getVersion() {
        return version;
    }

    public AccountStatus getStatus() {
        return status;
    }

    /** Holds that are not released yet, by hold id, in placement order. */
    public Map<String, Hold> getActiveHolds() {
        Map<String, Hold> active = new LinkedHashMap<>();
        holds.forEach((id, hold) -> {
            if (!hold.released()) {
                active.put(id, hold);
            }
        });
        return Map.copyOf(active);
    }

    // --- Command methods ---

    /**
     * Opens the account. Emits an AccountOpenedEvent.
     *
     * @param command the open account command
     * @return the domain event
     * @throws AccountAlreadyOpenedException if the account is already opened
     */
    public AccountOpenedEvent open(OpenAccountCommand command) {
        if (status != AccountStatus.PENDING) {
            throw new AccountAlreadyOpenedException(command.memberId());
        }

        if (command.openingBalance().isNegative()) {
            throw new NegativeBalanceException(command.openingBalance());
        }

        return new AccountOpenedEvent(
                command.accountId(),
                command.memberId(),
                command.openingBalance(),
                command.currencyCode(),
                command.openedAt(),
                AccountStatus.ACTIVE);
    }

    /**
     * Credits the account. Emits an AccountCreditedEvent.
     *
     * @param command the credit command
     * @return the domain event
     * @throws InvalidAccountStateException if account is not active
     */
    public AccountCreditedEvent credit(CreditAccountCommand command) {
        requireActive(command.accountId());

        return new AccountCreditedEvent(
                command.accountId(),
                command.memberId(),
                command.amount(),
                command.currencyCode(),
                command.descriptionCode(),
                command.idempotencyKey(),
                command.recordedAt());
    }

    /**
     * Debits the account. Emits an AccountDebitedEvent.
     *
     * @param command the debit command
     * @return the domain event
     * @throws InvalidAccountStateException          if account is not active
     * @throws InsufficientAvailableBalanceException if the available balance (net of holds) is below the amount
     * @throws NegativeBalanceException              if the resulting balance would be negative
     */
    public AccountDebitedEvent debit(DebitAccountCommand command) {
        requireActive(command.accountId());

        MoneyCents resultingBalance = balanceCents.subtract(command.amount());
        if (resultingBalance.isNegative()) {
            throw new NegativeBalanceException(resultingBalance);
        }

        if (command.amount().compareTo(availableCents) > 0) {
            throw new InsufficientAvailableBalanceException(availableCents, command.amount());
        }

        return new AccountDebitedEvent(
                command.accountId(),
                command.memberId(),
                command.amount(),
                command.currencyCode(),
                command.descriptionCode(),
                command.idempotencyKey(),
                command.recordedAt());
    }

    /**
     * Places a hold on the account. Emits a HoldPlacedEvent.
     *
     * @param command the place hold command
     * @return the domain event
     * @throws InvalidAccountStateException if account is not active
     */
    public HoldPlacedEvent placeHold(PlaceHoldCommand command) {
        requireActive(command.accountId());
        if (command.amount().isNegative() || command.amount().isZero()) {
            throw new IllegalArgumentException("Hold amount must be positive");
        }
        if (holds.containsKey(command.holdId())) {
            throw new IllegalArgumentException("Hold already exists: " + command.holdId());
        }
        if (command.amount().compareTo(availableCents) > 0) {
            throw new InsufficientAvailableBalanceException(availableCents, command.amount());
        }

        return new HoldPlacedEvent(
                command.accountId(),
                command.memberId(),
                command.holdId(),
                command.type(),
                command.amount(),
                command.expiresAt(),
                command.reasonCode(),
                command.idempotencyKey(),
                command.placedAt());
    }

    /**
     * Releases a hold. Emits a HoldReleasedEvent.
     *
     * @param command the release hold command
     * @return the domain event
     * @throws HoldAlreadyReleasedException if the hold was already released
     * @throws IllegalArgumentException     if the hold does not exist
     */
    public HoldReleasedEvent releaseHold(ReleaseHoldCommand command) {
        Hold hold = holds.get(command.holdId());
        if (hold == null) {
            throw new HoldNotFoundException(command.holdId());
        }
        if (hold.released()) {
            throw new HoldAlreadyReleasedException(command.holdId());
        }

        return new HoldReleasedEvent(
                command.accountId(), command.memberId(), command.holdId(), hold.amount(), command.releasedAt());
    }

    /**
     * Applies interest to the account. Emits an InterestCreditedEvent.
     *
     * @param command the apply interest command
     * @return the domain event
     * @throws InvalidAccountStateException if account is not active
     */
    public InterestCreditedEvent applyInterest(ApplyInterestCommand command) {
        requireActive(command.accountId());

        return new InterestCreditedEvent(
                command.accountId(),
                command.memberId(),
                command.interestAmount(),
                command.currencyCode(),
                command.creditedAt());
    }

    // --- Event replay handlers ---

    /**
     * Applies a domain event to mutate the aggregate state.
     * Used for event sourcing replay.
     *
     * @param event the domain event to apply
     */
    public void apply(DomainEvent event) {
        switch (event) {
            case AccountOpenedEvent e -> applyOpened(e);
            case AccountCreditedEvent e -> applyCredited(e);
            case AccountDebitedEvent e -> applyDebited(e);
            case HoldPlacedEvent e -> applyHoldPlaced(e);
            case HoldReleasedEvent e -> applyHoldReleased(e);
            case InterestCreditedEvent e -> applyInterestCredited(e);
            default ->
                throw new IllegalArgumentException(
                        "Unknown event type: " + event.getClass().getName());
        }
        version++;
    }

    private void applyOpened(AccountOpenedEvent event) {
        this.accountId = event.accountId();
        this.memberId = event.memberId();
        this.balanceCents = event.openingBalance();
        this.heldCents = MoneyCents.of(0);
        this.availableCents = event.openingBalance();
        this.status = event.status();
    }

    private void applyCredited(AccountCreditedEvent event) {
        this.balanceCents = balanceCents.add(event.amount());
        this.availableCents = availableCents.add(event.amount());
    }

    private void applyDebited(AccountDebitedEvent event) {
        this.balanceCents = balanceCents.subtract(event.amount());
        this.availableCents = availableCents.subtract(event.amount());
    }

    private void applyHoldPlaced(HoldPlacedEvent event) {
        this.heldCents = heldCents.add(event.amount());
        this.availableCents = availableCents.subtract(event.amount());
        Hold hold = new Hold(event.holdId(), event.accountId(), event.type(), event.amount(), event.expiresAt());
        holds.put(event.holdId(), hold);
    }

    private void applyHoldReleased(HoldReleasedEvent event) {
        Hold hold = holds.get(event.holdId());
        if (hold != null && !hold.released()) {
            this.heldCents = heldCents.subtract(hold.amount());
            this.availableCents = availableCents.add(hold.amount());
            holds.put(event.holdId(), hold.markAsReleased());
        }
    }

    private void applyInterestCredited(InterestCreditedEvent event) {
        this.balanceCents = balanceCents.add(event.interestAmount());
        this.availableCents = availableCents.add(event.interestAmount());
    }

    private void requireActive(String accountId) {
        if (status != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException(accountId, status.name(), AccountStatus.ACTIVE.name());
        }
    }
}
