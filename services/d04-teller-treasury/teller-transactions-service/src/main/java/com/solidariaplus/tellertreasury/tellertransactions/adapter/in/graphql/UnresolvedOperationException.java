package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.graphql;

import java.util.UUID;

class UnresolvedOperationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final UUID transactionId;

    UnresolvedOperationException(UUID transactionId) {
        super("The operation is not resolved yet; no cash changes hands");
        this.transactionId = transactionId;
    }

    UUID transactionId() {
        return transactionId;
    }
}
