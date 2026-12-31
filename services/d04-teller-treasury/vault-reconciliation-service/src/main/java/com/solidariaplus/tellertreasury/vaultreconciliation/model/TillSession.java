package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Till session of a teller. The expected cash follows the transactions of MS-08 while it is open. */
@Entity
@Table(name = "till_sessions")
public class TillSession {

    @Id
    private UUID sessionId;

    private String tellerSub;
    private String stationId;

    @Enumerated(EnumType.STRING)
    private SessionStatus status;

    private LocalDate businessDate;
    private long openingCashCents;
    private long expectedCashCents;
    private Long countedCashCents;
    private Long tellerWindowSummaryCents;
    private boolean divergence;
    private UUID openingAuthorizationId;
    private Long differenceCents;
    private Instant openedAt;
    private Instant closedAt;

    @ElementCollection
    @CollectionTable(name = "session_counts", joinColumns = @JoinColumn(name = "session_id"))
    private List<SessionCount> counts = new ArrayList<>();

    protected TillSession() {}

    public static TillSession open(
            String tellerSub, String stationId, CashCount count, LocalDate businessDate, Instant now) {
        TillSession session = new TillSession();
        session.sessionId = Uuid7.next(now);
        session.tellerSub = tellerSub;
        session.stationId = stationId;
        session.status = SessionStatus.OPEN;
        session.businessDate = businessDate;
        session.openingCashCents = count.total();
        session.expectedCashCents = count.total();
        session.openedAt = now;
        session.record(CountPhase.OPENING, count);
        return session;
    }

    /** The authorization of the Board that let the teller open with a pending difference. */
    public void authorizedBy(UUID authorizationId) {
        openingAuthorizationId = authorizationId;
    }

    public void acknowledgeDifference() {
        status = SessionStatus.ACKNOWLEDGED;
    }

    /** Cash received (positive) or paid out (negative) at the window. */
    public void apply(long changeCents) {
        expectedCashCents += changeCents;
    }

    /** Takes the figure of MS-08 when it differs from the own one (RF-09-06). */
    public boolean reconcileWith(long tellerWindowNetCents) {
        tellerWindowSummaryCents = openingCashCents + tellerWindowNetCents;
        divergence = tellerWindowSummaryCents != expectedCashCents;
        expectedCashCents = tellerWindowSummaryCents;
        return divergence;
    }

    /** Returns the shortage or overage, if any. */
    public Optional<SessionDifference> close(CashCount count, String justification, Instant now) {
        if (status != SessionStatus.OPEN) {
            throw new BusinessRuleException(BusinessRuleException.Code.SESSION_NOT_OPEN, "The session is not open");
        }
        long difference = count.total() - expectedCashCents;
        if (difference != 0 && (justification == null || justification.isBlank())) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.JUSTIFICATION_REQUIRED, "A difference requires a justification");
        }
        countedCashCents = count.total();
        differenceCents = difference;
        closedAt = now;
        status = difference == 0 ? SessionStatus.RECONCILED : SessionStatus.DIFFERENCE_PENDING_ACKNOWLEDGEMENT;
        record(CountPhase.CLOSING, count);
        return difference == 0
                ? Optional.empty()
                : Optional.of(new SessionDifference(sessionId, difference, justification.strip(), now));
    }

    private void record(CountPhase phase, CashCount count) {
        count.lines()
                .forEach(line ->
                        counts.add(new SessionCount(phase, Math.toIntExact(line.valueCents()), line.quantity())));
    }

    public UUID sessionId() {
        return sessionId;
    }

    public String tellerSub() {
        return tellerSub;
    }

    public String stationId() {
        return stationId;
    }

    public SessionStatus status() {
        return status;
    }

    public LocalDate businessDate() {
        return businessDate;
    }

    public long openingCashCents() {
        return openingCashCents;
    }

    public long expectedCashCents() {
        return expectedCashCents;
    }

    public Long countedCashCents() {
        return countedCashCents;
    }

    public Long differenceCents() {
        return differenceCents;
    }

    public Instant openedAt() {
        return openedAt;
    }

    public Instant closedAt() {
        return closedAt;
    }
}
