package com.solidariaplus.tellertreasury.tellertransactions.domain;

import java.util.Objects;
import java.util.UUID;

public record ReversalId(UUID value) {

    public ReversalId {
        Objects.requireNonNull(value, "id");
    }

    public static ReversalId random() {
        return new ReversalId(UUID.randomUUID());
    }
}
