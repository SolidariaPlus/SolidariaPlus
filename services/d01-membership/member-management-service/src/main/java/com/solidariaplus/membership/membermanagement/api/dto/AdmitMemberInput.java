package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.UUID;

public record AdmitMemberInput(
        @NotNull UUID memberId,
        @NotNull @Positive Integer certificateNumber,
        @NotNull @PastOrPresent LocalDate admissionDate) {}
