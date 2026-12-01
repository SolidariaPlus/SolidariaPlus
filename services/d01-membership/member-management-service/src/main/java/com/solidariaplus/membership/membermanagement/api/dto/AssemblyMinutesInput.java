package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** A blank {@code number} is reported as ASSEMBLY_MINUTES_REQUIRED. */
public record AssemblyMinutesInput(
        @NotNull @Size(max = 50) String number,
        @NotNull @PastOrPresent LocalDate date) {}
