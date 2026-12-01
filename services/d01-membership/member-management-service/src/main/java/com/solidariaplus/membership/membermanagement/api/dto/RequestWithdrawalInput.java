package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

public record RequestWithdrawalInput(
        @NotNull UUID memberId,
        @NotNull @PositiveOrZero Long positionCents,
        @NotNull @PositiveOrZero Long obligationsCents) {}
