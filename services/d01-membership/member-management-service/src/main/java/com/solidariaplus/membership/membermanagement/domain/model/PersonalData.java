package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.Objects;

/** Personal data of a member, always ciphertext inside the domain (data model D-01 section 1). */
public record PersonalData(
        String fullNameEnc,
        String identityNumberEnc,
        String identityNumberBidx,
        String phoneEnc,
        String emailEnc,
        String addressEnc) {

    public PersonalData {
        Objects.requireNonNull(fullNameEnc);
        Objects.requireNonNull(identityNumberEnc);
        Objects.requireNonNull(identityNumberBidx);
        Objects.requireNonNull(phoneEnc);
        Objects.requireNonNull(emailEnc);
        Objects.requireNonNull(addressEnc);
    }

    /** A {@code null} argument keeps the current value. */
    public PersonalData withContact(String newPhoneEnc, String newEmailEnc, String newAddressEnc) {
        return new PersonalData(
                fullNameEnc,
                identityNumberEnc,
                identityNumberBidx,
                Objects.requireNonNullElse(newPhoneEnc, phoneEnc),
                Objects.requireNonNullElse(newEmailEnc, emailEnc),
                Objects.requireNonNullElse(newAddressEnc, addressEnc));
    }
}
