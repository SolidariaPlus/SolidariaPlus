package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.constraints.Size;

public class ContactDetailsInput {
    @Size(max = 20) private String phone;

    @Size(max = 255) private String email;

    @Size(max = 500) private String address;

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
}
