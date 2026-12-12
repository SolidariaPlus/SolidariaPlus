package com.solidariaplus.membership.membermanagement.api.dto;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** {@code birthDate} and {@code bondEvidenceDescription} are validated; data model D-01 stores neither. */
public record RegisterCandidateInput(
        @NotBlank @Size(max = 255) String fullName,
        @NotBlank String identityNumber,
        @NotNull @Past LocalDate birthDate,
        @NotBlank @Size(max = 20) String phone,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 500) String address,
        @NotNull BondType bondType,
        @NotBlank @Size(max = 1000) String bondEvidenceDescription) {}
