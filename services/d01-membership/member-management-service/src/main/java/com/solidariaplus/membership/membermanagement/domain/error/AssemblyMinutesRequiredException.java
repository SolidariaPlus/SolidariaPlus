package com.solidariaplus.membership.membermanagement.domain.error;

public class AssemblyMinutesRequiredException extends DomainException {
    public AssemblyMinutesRequiredException() {
        super("ASSEMBLY_MINUTES_REQUIRED", "Assembly minutes are required for exclusion");
    }
}
