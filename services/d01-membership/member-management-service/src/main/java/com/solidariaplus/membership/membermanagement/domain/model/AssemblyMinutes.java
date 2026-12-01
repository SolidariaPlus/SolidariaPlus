package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.LocalDate;
import java.util.Objects;

public record AssemblyMinutes(String number, LocalDate date) {
    public AssemblyMinutes {
        Objects.requireNonNull(number);
        Objects.requireNonNull(date);
    }
}
