package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.Objects;

public final class ContactDetails {
    private final String phone;
    private final String email;
    private final String address;

    public ContactDetails(String phone, String email, String address) {
        this.phone = phone;
        this.email = email;
        this.address = address;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getAddress() {
        return address;
    }

    public ContactDetails withPhone(String phone) {
        return new ContactDetails(phone, this.email, this.address);
    }

    public ContactDetails withEmail(String email) {
        return new ContactDetails(this.phone, email, this.address);
    }

    public ContactDetails withAddress(String address) {
        return new ContactDetails(this.phone, this.email, address);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ContactDetails that = (ContactDetails) o;
        return Objects.equals(phone, that.phone)
                && Objects.equals(email, that.email)
                && Objects.equals(address, that.address);
    }

    @Override
    public int hashCode() {
        return Objects.hash(phone, email, address);
    }

    @Override
    public String toString() {
        return "ContactDetails{phone='***', email='***', address='***'}";
    }
}
