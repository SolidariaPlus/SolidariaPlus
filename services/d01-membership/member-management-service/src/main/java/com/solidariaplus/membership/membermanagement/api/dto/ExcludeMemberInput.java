package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public class ExcludeMemberInput {
    @NotNull private UUID memberId;

    @NotNull @Valid private AssemblyMinutesInput assemblyMinutes;

    public UUID getMemberId() {
        return memberId;
    }

    public void setMemberId(UUID memberId) {
        this.memberId = memberId;
    }

    public AssemblyMinutesInput getAssemblyMinutes() {
        return assemblyMinutes;
    }

    public void setAssemblyMinutes(AssemblyMinutesInput assemblyMinutes) {
        this.assemblyMinutes = assemblyMinutes;
    }
}
