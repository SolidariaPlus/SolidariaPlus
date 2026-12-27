package com.solidariaplus.tellertreasury.tellertransactions.domain;

/** Token subject of a teller or a Board member. */
public record Subject(String value) {

    public Subject {
        if (value == null || value.isBlank()) {
            throw DomainException.invalid("A subject is required");
        }
    }
}
