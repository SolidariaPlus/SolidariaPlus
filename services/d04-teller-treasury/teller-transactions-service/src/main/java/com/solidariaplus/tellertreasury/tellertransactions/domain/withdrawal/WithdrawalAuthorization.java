package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;

/** Code of the member app, or a statement recorded by the teller (ADR-025). */
public sealed interface WithdrawalAuthorization {

    record Code(WithdrawalCode code) implements WithdrawalAuthorization {}

    record Attestation(String statement) implements WithdrawalAuthorization {}

    static WithdrawalAuthorization of(String code, String attestation) {
        boolean hasAttestation = attestation != null && !attestation.isBlank();
        if ((code != null) == hasAttestation) {
            throw DomainException.invalid("Exactly one of withdrawal code or attestation is required");
        }
        return hasAttestation ? new Attestation(attestation) : new Code(new WithdrawalCode(code));
    }
}
