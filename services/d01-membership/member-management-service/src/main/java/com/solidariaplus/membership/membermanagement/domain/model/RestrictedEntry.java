package com.solidariaplus.membership.membermanagement.domain.model;

/** One person of a restricted list; either value may be absent. Never logged nor published. */
public record RestrictedEntry(String entryRef, String identityNumber, String fullName) {

    @Override
    public String toString() {
        return "RestrictedEntry[entryRef=" + entryRef + "]";
    }
}
