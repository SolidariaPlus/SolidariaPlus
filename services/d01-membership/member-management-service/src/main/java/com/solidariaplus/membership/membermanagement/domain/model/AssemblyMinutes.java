package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.LocalDate;
import java.util.Objects;

public final class AssemblyMinutes {
    private final String number;
    private final LocalDate date;

    public AssemblyMinutes(String number, LocalDate date) {
        this.number = Objects.requireNonNull(number, "Assembly minutes number cannot be null");
        this.date = Objects.requireNonNull(date, "Assembly minutes date cannot be null");
    }

    public String getNumber() {
        return number;
    }

    public LocalDate getDate() {
        return date;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        AssemblyMinutes that = (AssemblyMinutes) o;
        return Objects.equals(number, that.number) && Objects.equals(date, that.date);
    }

    @Override
    public int hashCode() {
        return Objects.hash(number, date);
    }

    @Override
    public String toString() {
        return "AssemblyMinutes{number='" + number + "', date=" + date + '}';
    }
}
