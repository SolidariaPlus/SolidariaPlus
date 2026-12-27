package com.solidariaplus.tellertreasury.tellertransactions.domain.session;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import java.time.Instant;
import java.time.LocalDate;

/** Local replica of a till session owned by MS-09. */
public record TillSession(
        SessionId id,
        Subject teller,
        String stationId,
        MoneyCents openingCash,
        LocalDate businessDate,
        Instant openedAt,
        Instant closedAt) {

    public static TillSession open(
            SessionId id, Subject teller, String stationId, MoneyCents openingCash, LocalDate date, Instant at) {
        return new TillSession(id, teller, stationId, openingCash, date, at, null);
    }

    public static DomainException notOpen() {
        return new DomainException(
                DomainException.Code.TELLER_SESSION_NOT_OPEN, "The acting teller has no open session");
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public void ensureOperableBy(Subject actor) {
        if (!isOpen() || !teller.equals(actor)) {
            throw notOpen();
        }
    }

    public TillSession close(Instant at) {
        return new TillSession(id, teller, stationId, openingCash, businessDate, openedAt, at);
    }
}
