package com.solidariaplus.tellertreasury.tellertransactions.domain.transaction;

public enum Direction {
    IN,
    OUT;

    public Direction opposite() {
        return this == IN ? OUT : IN;
    }
}
