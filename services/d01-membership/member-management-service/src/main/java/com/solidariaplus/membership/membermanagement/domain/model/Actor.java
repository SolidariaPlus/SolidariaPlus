package com.solidariaplus.membership.membermanagement.domain.model;

/** Who asked for something, for the audit trail: opaque subject of MS-17 and role. */
public record Actor(String subject, String role) {}
