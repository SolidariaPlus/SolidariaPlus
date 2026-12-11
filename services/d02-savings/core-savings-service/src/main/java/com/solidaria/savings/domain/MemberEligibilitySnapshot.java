package com.solidaria.savings.domain;

/**
 * Snapshot of member eligibility for transaction authorization.
 */
public record MemberEligibilitySnapshot(String memberRef, boolean canTransact, int version) {}
