package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ExcludeMemberInput(
        @NotNull UUID memberId, @NotNull @Valid AssemblyMinutesInput assemblyMinutes) {}
