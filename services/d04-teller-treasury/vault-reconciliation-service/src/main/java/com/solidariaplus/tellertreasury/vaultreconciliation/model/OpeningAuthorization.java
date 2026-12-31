package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Lets a teller open once while a difference is pending (RF-09-10). */
@Entity
@Table(name = "opening_authorizations")
public class OpeningAuthorization {

    @Id
    private UUID authorizationId;

    private String tellerSub;
    private String reason;
    private String authorizedBySub;
    private Instant authorizedAt;

    protected OpeningAuthorization() {}

    public static OpeningAuthorization grant(String tellerSub, String reason, String boardSub, Instant now) {
        if (boardSub.equals(tellerSub)) {
            throw new BusinessRuleException(
                    BusinessRuleException.Code.SAME_PERSON_NOT_ALLOWED, "Another person must authorize it");
        }
        OpeningAuthorization authorization = new OpeningAuthorization();
        authorization.authorizationId = Uuid7.next(now);
        authorization.tellerSub = tellerSub;
        authorization.reason = reason;
        authorization.authorizedBySub = boardSub;
        authorization.authorizedAt = now;
        return authorization;
    }

    public UUID authorizationId() {
        return authorizationId;
    }

    public String tellerSub() {
        return tellerSub;
    }

    public String reason() {
        return reason;
    }

    public Instant authorizedAt() {
        return authorizedAt;
    }
}
