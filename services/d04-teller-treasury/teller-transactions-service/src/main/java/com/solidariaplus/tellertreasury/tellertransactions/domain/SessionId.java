package com.solidariaplus.tellertreasury.tellertransactions.domain;

import java.util.Objects;
import java.util.UUID;

public record SessionId(UUID value) {

    public SessionId {
        Objects.requireNonNull(value, "id");
    }

    public static SessionId random() {
        return new SessionId(UUID.randomUUID());
    }
}
