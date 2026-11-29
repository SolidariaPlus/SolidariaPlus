package com.solidariaplus.membership.membermanagement.api.dto;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegisterCandidateInput {
    @NotBlank @Size(max = 255) private String fullName;

    @NotBlank @Pattern(regexp = "^[0-9]{10}$") private String identityNumber;

    @NotBlank private String birthDate;

    @NotBlank @Size(max = 20) private String phone;

    @NotBlank @Size(max = 255) private String email;

    @NotBlank @Size(max = 500) private String address;

    @NotNull private BondType bondType;

    @NotBlank @Size(max = 1000) private String bondEvidenceDescription;

    // Getters and setters
    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getIdentityNumber() {
        return identityNumber;
    }

    public void setIdentityNumber(String identityNumber) {
        this.identityNumber = identityNumber;
    }

    public String getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(String birthDate) {
        this.birthDate = birthDate;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public BondType getBondType() {
        return bondType;
    }

    public void setBondType(BondType bondType) {
        this.bondType = bondType;
    }

    public String getBondEvidenceDescription() {
        return bondEvidenceDescription;
    }

    public void setBondEvidenceDescription(String bondEvidenceDescription) {
        this.bondEvidenceDescription = bondEvidenceDescription;
    }
}
