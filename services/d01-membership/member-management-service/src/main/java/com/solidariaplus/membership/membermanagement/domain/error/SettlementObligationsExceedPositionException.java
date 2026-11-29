package com.solidariaplus.membership.membermanagement.domain.error;

public class SettlementObligationsExceedPositionException extends DomainException {
    public SettlementObligationsExceedPositionException() {
        super("SETTLEMENT_OBLIGATIONS_EXCEED_POSITION", "Settlement obligations exceed position");
    }
}
