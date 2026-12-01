package com.solidariaplus.membership.membermanagement.domain.model;

import java.util.UUID;

/** A member to screen, with the values still encrypted. */
public record ScreeningSubject(UUID memberId, String identityNumberEnc, String fullNameEnc) {}
