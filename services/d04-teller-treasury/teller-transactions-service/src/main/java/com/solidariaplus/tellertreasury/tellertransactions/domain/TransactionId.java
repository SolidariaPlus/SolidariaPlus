package com.solidariaplus.tellertreasury.tellertransactions.domain;

import java.util.Objects;
import java.util.UUID;

public record TransactionId(UUID value) {

    public TransactionId {
        Objects.requireNonNull(value, "id");
    }

    public static TransactionId random() {
        return new TransactionId(UUID.randomUUID());
    }
}
